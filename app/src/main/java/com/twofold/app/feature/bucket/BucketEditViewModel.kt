package com.twofold.app.feature.bucket

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.BucketQueries
import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketDraft
import com.twofold.app.domain.model.BucketEdit
import com.twofold.app.domain.model.BucketException
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.BucketValidation
import com.twofold.app.domain.model.BucketValidationError
import com.twofold.app.domain.model.BuiltInCategory
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.repository.BucketRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class BucketFormState(
    val kind: BucketKind = BucketKind.BUCKET,
    val title: String = "",
    val description: String = "",
    val notes: String = "",
    val scope: ItemScope = ItemScope.SHARED,
    val category: BucketCategory = BucketCategory.BuiltIn(BuiltInCategory.EXPERIENCES),
    /** True while the user is typing a brand-new category name instead of choosing an existing one. */
    val customMode: Boolean = false,
    val customText: String = "",
    val priority: BucketPriority = BucketPriority.MEDIUM,
    val targetDate: LocalDate? = null,
    val isNew: Boolean = true,
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved/deleted (or if the item no longer exists) so the screen can close. */
    val finished: Boolean = false,
)

@HiltViewModel
class BucketEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: BucketRepository,
) : ViewModel() {

    /** Null when creating a new item. */
    private val itemId: String? = savedStateHandle[ARG_ITEM_ID]

    private val _state = MutableStateFlow(BucketFormState(isNew = itemId == null, isLoading = itemId != null))
    val state: StateFlow<BucketFormState> = _state.asStateFlow()

    /**
     * Categories to offer: only the built-in ones. A category typed under "Custom" belongs to that one item and is never
     * added to this list.
     */
    val categories: StateFlow<List<BucketCategory>> = MutableStateFlow(BucketQueries.categories(emptyList())).asStateFlow()

    init {
        if (itemId != null) load(itemId)
    }

    private fun load(id: String) {
        viewModelScope.launch {
            val item = repository.get(id)
            if (item == null) {
                _state.update { it.copy(isLoading = false, finished = true) }
                return@launch
            }
            _state.update {
                it.copy(
                    kind = item.kind,
                    title = item.title,
                    description = item.description,
                    notes = item.notes,
                    scope = item.scope,
                    category = item.category,
                    // A custom category opens in Custom mode with its text filled in.
                    customMode = item.category is BucketCategory.Custom,
                    customText = (item.category as? BucketCategory.Custom)?.name.orEmpty(),
                    priority = item.priority,
                    targetDate = item.targetDate,
                    isNew = false,
                    isLoading = false,
                )
            }
        }
    }

    fun onKindChange(value: BucketKind) = edit { copy(kind = value) }
    fun onTitleChange(value: String) = edit { copy(title = value) }
    fun onDescriptionChange(value: String) = edit { copy(description = value) }
    fun onNotesChange(value: String) = edit { copy(notes = value) }
    fun onScopeChange(value: ItemScope) = edit { copy(scope = value) }
    fun onPriorityChange(value: BucketPriority) = edit { copy(priority = value) }
    fun onTargetDateChange(value: LocalDate?) = edit { copy(targetDate = value) }
    fun onCategoryChosen(value: BucketCategory) = edit { copy(category = value, customMode = false) }
    fun onNewCategory() = edit { copy(customMode = true) }
    fun onCustomTextChange(value: String) = edit { copy(customText = value.take(BucketCategory.MAX_CUSTOM_LENGTH + 10)) }

    private fun edit(change: BucketFormState.() -> BucketFormState) = _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val category = if (form.customMode) BucketCategory.parse(form.customText) else form.category
        val edit = BucketEdit(
            kind = form.kind,
            title = form.title,
            description = form.description,
            notes = form.notes,
            category = category,
            priority = form.priority,
            targetDate = form.targetDate,
        )
        BucketValidation.validate(edit)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = if (itemId == null) {
                repository.create(BucketDraft(form.scope, edit)).map { }
            } else {
                repository.update(itemId, edit)
            }
            finish(result)
        }
    }

    fun delete() {
        val id = itemId ?: return
        if (_state.value.isSaving) return
        _state.update { it.copy(isSaving = true) }
        viewModelScope.launch { finish(repository.delete(id)) }
    }

    private fun finish(result: Result<Unit>) = _state.update {
        if (result.isSuccess) it.copy(isSaving = false, finished = true) else it.copy(isSaving = false, errorRes = result.exceptionOrNull().errorRes())
    }

    private fun Throwable?.errorRes(): Int = when (this) {
        is BucketException.Invalid -> error.messageRes()
        is BucketException.NotFound -> R.string.bucket_err_not_found
        is BucketException.NotYours -> R.string.err_not_yours
        is BucketException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_ITEM_ID = "itemId"
    }
}

@StringRes
internal fun BucketValidationError.messageRes(): Int = when (this) {
    BucketValidationError.TitleEmpty -> R.string.bucket_err_title_empty
    BucketValidationError.TitleTooLong -> R.string.bucket_err_title_long
    BucketValidationError.DescriptionTooLong -> R.string.bucket_err_description_long
    BucketValidationError.NotesTooLong -> R.string.bucket_err_notes_long
    BucketValidationError.CategoryInvalid -> R.string.bucket_err_category
}
