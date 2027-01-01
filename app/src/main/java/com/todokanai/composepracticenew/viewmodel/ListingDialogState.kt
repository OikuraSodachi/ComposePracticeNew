package com.todokanai.composepracticenew.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.todokanai.composepracticenew.model.FailureReason

class ListingDialogState : ScreenDialogState() {
    var unreadableEntries by mutableStateOf<List<FailureReason>?>(null); private set

    fun openUnreadableEntries(reasons: List<FailureReason>) { beginOpening(); unreadableEntries = reasons }
    fun dismissUnreadableEntries() { unreadableEntries = null }

    override fun dismissAll() {
        unreadableEntries = null
    }
}
