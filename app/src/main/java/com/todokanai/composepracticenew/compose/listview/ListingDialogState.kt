package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.ScreenDialogState
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.viewmodel.ListingDialogViewModel

class ListingDialogState : ScreenDialogState() {
    var unreadableEntries by mutableStateOf<List<FailureReason>?>(null); private set

    fun openUnreadableEntries(reasons: List<FailureReason>) { beginOpening(); unreadableEntries = reasons }
    fun dismissUnreadableEntries() { unreadableEntries = null }

    override fun dismissAll() {
        unreadableEntries = null
    }
}

@Composable
fun rememberListingDialogState(): ListingDialogState = rememberScreenDialogState(hiltViewModel<ListingDialogViewModel>().state)
