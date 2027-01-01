package com.todokanai.composepracticenew.viewmodel

class ArchiveViewDialogState : ScreenDialogState() {
    val entryActions = EntryActionDialogs(::beginOpening)

    override fun dismissAll() = entryActions.dismissAll()
}
