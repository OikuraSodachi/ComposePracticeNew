package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.ui.model.ArchiveSelectMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ArchiveSelectionStateHolder {

    private val _state = MutableStateFlow<ArchiveSelection>(ArchiveSelection.None)

    val state: StateFlow<ArchiveSelection> = _state.asStateFlow()

    fun startMultiSelect(anchor: ArchiveEntryKey) {
        _state.update { current -> if (current == ArchiveSelection.None) ArchiveSelection.MultiSelect(setOf(anchor)) else current }
    }

    fun toggle(key: ArchiveEntryKey) = editSelection { keys -> if (key in keys) keys - key else keys + key }

    fun replaceSelection(keys: Set<ArchiveEntryKey>) = editSelection { keys }

    fun endMultiSelect() {
        _state.update { current -> if (current is ArchiveSelection.MultiSelect) ArchiveSelection.None else current }
    }

    fun <T : Any> takeSelected(pick: (Set<ArchiveEntryKey>) -> T?): T? {
        var taken: T? = null
        _state.update { current ->
            taken = (current as? ArchiveSelection.MultiSelect)?.keys?.let(pick)
            if (taken == null) current else ArchiveSelection.None
        }
        return taken
    }

    fun startMoving(pick: (Set<ArchiveEntryKey>) -> ArchiveEntrySelection<ArchiveEntryKey.Placed>?) {
        _state.update { current ->
            (current as? ArchiveSelection.MultiSelect)?.keys?.let(pick)?.let(ArchiveSelection::Moving) ?: current
        }
    }

    fun takeMoving(): ArchiveEntrySelection<ArchiveEntryKey.Placed>? {
        var taken: ArchiveEntrySelection<ArchiveEntryKey.Placed>? = null
        _state.update { current ->
            taken = (current as? ArchiveSelection.Moving)?.selection
            if (taken == null) current else ArchiveSelection.None
        }
        return taken
    }

    fun cancelMoving() {
        _state.update { current -> if (current is ArchiveSelection.Moving) ArchiveSelection.None else current }
    }

    fun reset() { _state.value = ArchiveSelection.None }

    private fun editSelection(edit: (Set<ArchiveEntryKey>) -> Set<ArchiveEntryKey>) {
        _state.update { current -> if (current is ArchiveSelection.MultiSelect) ArchiveSelection.MultiSelect(edit(current.keys)) else current }
    }
}

sealed interface ArchiveSelection {
    val mode: ArchiveSelectMode

    data object None : ArchiveSelection {
        override val mode = ArchiveSelectMode.NONE
    }

    data class MultiSelect(val keys: Set<ArchiveEntryKey>) : ArchiveSelection {
        override val mode = ArchiveSelectMode.MULTI_SELECT
    }

    data class Moving(val selection: ArchiveEntrySelection<ArchiveEntryKey.Placed>) : ArchiveSelection {
        override val mode = ArchiveSelectMode.MOVING
    }
}
