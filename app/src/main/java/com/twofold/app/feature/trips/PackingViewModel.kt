package com.twofold.app.feature.trips

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.model.PackingCategory
import com.twofold.app.domain.model.PackingEntry
import com.twofold.app.domain.model.PackingException
import com.twofold.app.domain.model.PackingGroup
import com.twofold.app.domain.model.PackingItem
import com.twofold.app.domain.model.PackingLogic
import com.twofold.app.domain.model.PackingProgress
import com.twofold.app.domain.model.PackingTemplate
import com.twofold.app.domain.model.PackingValidation
import com.twofold.app.domain.model.PackingValidationError
import com.twofold.app.domain.model.TemplateException
import com.twofold.app.domain.model.TemplateValidation
import com.twofold.app.domain.model.TemplateValidationError
import com.twofold.app.domain.repository.PackingRepository
import com.twofold.app.domain.repository.PackingTemplateRepository
import com.twofold.app.domain.repository.TripRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PackingUiState(
    val tripName: String = "",
    /** Every item, still-to-pack first then packed (what "save as a template" uses). */
    val items: List<PackingItem> = emptyList(),
    /** The same items split by category (categories with nothing in them left out). */
    val groups: List<PackingGroup> = emptyList(),
    /** The category the next added item gets. */
    val draftCategory: PackingCategory = PackingCategory.OTHER,
    /** Null while a listed category is chosen; the typed text (maybe empty) while "Custom" is chosen. */
    val draftCustom: String? = null,
    val progress: PackingProgress = PackingProgress(packed = 0, total = 0),
    val templates: List<PackingTemplate> = emptyList(),
    /** What is typed in the "add something" box. */
    val draft: String = "",
    @StringRes val draftErrorRes: Int? = null,
    val isLoading: Boolean = true,
    /** True once we know the trip does not exist (e.g. your partner deleted it), so the screen should close. */
    val missing: Boolean = false,
)

/** What the "add an item" box holds, gathered so the state can be built from one combine. */
private data class DraftParts(val text: String, val errorRes: Int?, val category: PackingCategory, val custom: String?)

/** A one-off message for the snackbar. */
sealed interface PackingMessage {
    data class FromTemplate(val templateName: String, val added: Int, val skipped: Int) : PackingMessage
    data class SavedTemplate(val name: String) : PackingMessage
    data class Unchecked(val count: Int) : PackingMessage
    data class Failed(@StringRes val messageRes: Int) : PackingMessage
}

@HiltViewModel
class PackingViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val packing: PackingRepository,
    private val templates: PackingTemplateRepository,
    tripRepository: TripRepository,
) : ViewModel() {

    private val tripId: String = checkNotNull(savedStateHandle[ARG_TRIP_ID]) { "tripId is required" }

    private val draft = MutableStateFlow("")
    private val draftError = MutableStateFlow<Int?>(null)
    private val draftCategory = MutableStateFlow(PackingCategory.OTHER)
    private val draftCustom = MutableStateFlow<String?>(null)
    private val messageChannel = Channel<PackingMessage>(Channel.BUFFERED)
    val messages: Flow<PackingMessage> = messageChannel.receiveAsFlow()

    val state: StateFlow<PackingUiState> = combine(
        tripRepository.observe(tripId),
        packing.observeForTrip(tripId),
        templates.observeAll(),
        combine(draft, draftError, draftCategory, draftCustom) { text, error, category, custom ->
            DraftParts(text, error, category, custom)
        },
    ) { trip, items, allTemplates, (draftText, draftErrorRes, category, custom) ->
        if (trip == null) {
            PackingUiState(isLoading = false, missing = true)
        } else {
            PackingUiState(
                tripName = trip.name,
                items = PackingLogic.ordered(items),
                groups = PackingLogic.grouped(items),
                draftCategory = category,
                draftCustom = custom,
                progress = PackingLogic.progress(items),
                templates = allTemplates.sortedBy { it.name.lowercase() },
                draft = draftText,
                draftErrorRes = draftErrorRes,
                isLoading = false,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PackingUiState())

    fun onDraftChange(value: String) {
        draft.value = value
        draftError.value = null
    }

    fun onDraftCategoryChange(value: PackingCategory, custom: String?) {
        draftCategory.value = value
        draftCustom.value = custom
    }

    fun addDraft() {
        val text = draft.value
        PackingValidation.validateName(text)?.let {
            draftError.value = it.messageRes()
            return
        }
        // Clear the box at once so a quick second tap cannot add the same item twice.
        draft.value = ""
        viewModelScope.launch {
            packing.add(tripId, text, draftCategory.value, draftCustom.value).onFailure { fail(it) }
        }
    }

    fun setPacked(item: PackingItem, packed: Boolean) {
        viewModelScope.launch { packing.setPacked(item.id, packed).onFailure { fail(it) } }
    }

    fun update(item: PackingItem, name: String, category: PackingCategory, custom: String?) {
        viewModelScope.launch { packing.update(item.id, name, category, custom).onFailure { fail(it) } }
    }

    /** Puts every packed item back to still-to-pack, so a list can be used again for the next trip. */
    fun uncheckAll() {
        viewModelScope.launch {
            packing.uncheckAll(tripId)
                .onSuccess { messageChannel.send(PackingMessage.Unchecked(it)) }
                .onFailure { fail(it) }
        }
    }

    fun delete(item: PackingItem) {
        viewModelScope.launch { packing.delete(item.id).onFailure { fail(it) } }
    }

    /** Adds the template's items that are not already on the list, then says how many that was. */
    fun applyTemplate(template: PackingTemplate) {
        viewModelScope.launch {
            packing.addMany(tripId, template.items)
                .onSuccess { added ->
                    val distinct = TemplateValidation.normalizeItems(template.items).size
                    messageChannel.send(PackingMessage.FromTemplate(template.name, added, skipped = distinct - added))
                }
                .onFailure { fail(it) }
        }
    }

    /** Saves the items on the list (names and categories, nothing about what is packed) as a new template. */
    fun saveAsTemplate(name: String) {
        val items = state.value.items.map { PackingEntry(it.name, it.category) }
        viewModelScope.launch {
            templates.create(name, items)
                .onSuccess { messageChannel.send(PackingMessage.SavedTemplate(TemplateValidation.normalizeName(name))) }
                .onFailure { fail(it) }
        }
    }

    fun deleteTemplate(template: PackingTemplate) {
        viewModelScope.launch { templates.delete(template.id).onFailure { fail(it) } }
    }

    private suspend fun fail(error: Throwable) {
        messageChannel.send(PackingMessage.Failed(error.messageRes()))
    }

    private fun Throwable.messageRes(): Int = when (this) {
        is PackingException.Invalid -> error.messageRes()
        is PackingException.NotFound -> R.string.packing_err_not_found
        is PackingException.TripNotFound -> R.string.trip_err_not_found
        is PackingException.NoActiveSpace -> R.string.reminder_err_no_space
        is TemplateException.Invalid -> error.messageRes()
        is TemplateException.NotFound -> R.string.template_err_not_found
        is TemplateException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_TRIP_ID = "tripId"
    }
}

@StringRes
internal fun PackingValidationError.messageRes(): Int = when (this) {
    PackingValidationError.NameEmpty -> R.string.packing_err_name_empty
    PackingValidationError.NameTooLong -> R.string.packing_err_name_long
}

@StringRes
internal fun TemplateValidationError.messageRes(): Int = when (this) {
    TemplateValidationError.NameEmpty -> R.string.template_err_name_empty
    TemplateValidationError.NameTooLong -> R.string.template_err_name_long
    TemplateValidationError.NoItems -> R.string.template_err_no_items
    TemplateValidationError.TooManyItems -> R.string.template_err_too_many
    TemplateValidationError.ItemTooLong -> R.string.template_err_item_long
}
