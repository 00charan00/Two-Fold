package com.twofold.app.feature.trips

import androidx.annotation.StringRes
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.model.PackingCategory
import com.twofold.app.domain.model.PackingEntry
import com.twofold.app.domain.model.PackingValidation
import com.twofold.app.domain.model.TemplateException
import com.twofold.app.domain.model.TemplateValidation
import com.twofold.app.domain.repository.PackingTemplateRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One line of the template being edited. [key] is stable while editing, so the right row keeps its focus and state. */
data class TemplateRow(val key: Int, val name: String, val category: PackingCategory)

data class TemplateFormState(
    val name: String = "",
    val rows: List<TemplateRow> = emptyList(),
    /** What is typed in the "add an item" box. */
    val draft: String = "",
    val draftCategory: PackingCategory = PackingCategory.OTHER,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    @StringRes val errorRes: Int? = null,
    /** Set once saved (or if the template no longer exists) so the screen can close. */
    val finished: Boolean = false,
)

@HiltViewModel
class TemplateEditViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PackingTemplateRepository,
) : ViewModel() {

    private val templateId: String = checkNotNull(savedStateHandle[ARG_TEMPLATE_ID]) { "templateId is required" }

    private var nextKey = 0

    private val _state = MutableStateFlow(TemplateFormState())
    val state: StateFlow<TemplateFormState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val template = repository.get(templateId)
            if (template == null) {
                _state.update { it.copy(isLoading = false, finished = true) }
                return@launch
            }
            val rows = template.items.map { TemplateRow(nextKey++, it.name, it.category) }
            _state.update { it.copy(name = template.name, rows = rows, isLoading = false) }
        }
    }

    fun onNameChange(value: String) = edit { copy(name = value) }

    fun onRowNameChange(key: Int, value: String) =
        edit { copy(rows = rows.map { if (it.key == key) it.copy(name = value) else it }) }

    fun onRowCategoryChange(key: Int, value: PackingCategory) =
        edit { copy(rows = rows.map { if (it.key == key) it.copy(category = value) else it }) }

    fun removeRow(key: Int) = edit { copy(rows = rows.filterNot { it.key == key }) }

    fun onDraftChange(value: String) = edit { copy(draft = value) }

    fun onDraftCategoryChange(value: PackingCategory) = edit { copy(draftCategory = value) }

    /** Adds the typed item to the end of the template. A name that is already there is not added twice. */
    fun addDraft() {
        val form = _state.value
        PackingValidation.validateName(form.draft)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        val already = PackingValidation.clean(form.draft).lowercase() in form.rows.map { PackingValidation.clean(it.name).lowercase() }
        if (already) {
            _state.update { it.copy(draft = "", errorRes = null) }
            return
        }
        val row = TemplateRow(nextKey++, PackingValidation.clean(form.draft), form.draftCategory)
        _state.update { it.copy(rows = it.rows + row, draft = "", errorRes = null) }
    }

    private fun edit(change: TemplateFormState.() -> TemplateFormState) = _state.update { it.change().copy(errorRes = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return
        val entries = form.rows.map { PackingEntry(it.name, it.category) }
        TemplateValidation.validate(form.name, entries)?.let { error ->
            _state.update { it.copy(errorRes = error.messageRes()) }
            return
        }
        _state.update { it.copy(isSaving = true, errorRes = null) }
        viewModelScope.launch {
            val result = repository.update(templateId, form.name, entries)
            _state.update {
                if (result.isSuccess) it.copy(isSaving = false, finished = true) else it.copy(isSaving = false, errorRes = result.exceptionOrNull().errorRes())
            }
        }
    }

    private fun Throwable?.errorRes(): Int = when (this) {
        is TemplateException.Invalid -> error.messageRes()
        is TemplateException.NotFound -> R.string.template_err_not_found
        is TemplateException.NoActiveSpace -> R.string.reminder_err_no_space
        else -> R.string.err_unknown
    }

    companion object {
        const val ARG_TEMPLATE_ID = "templateId"
    }
}
