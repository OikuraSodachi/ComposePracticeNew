package com.todokanai.composepracticenew.viewmodel

class RemoteBottomButtonDialogState : ScreenDialogState() {
    val entryActions = EntryActionDialogs(::beginOpening)

    override fun dismissAll() = entryActions.dismissAll()
}
