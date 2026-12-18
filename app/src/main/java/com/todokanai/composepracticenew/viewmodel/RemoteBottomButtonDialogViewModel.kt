package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import com.todokanai.composepracticenew.compose.listview.RemoteBottomButtonDialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class RemoteBottomButtonDialogViewModel @Inject constructor() : ViewModel() {
    val state = RemoteBottomButtonDialogState()
}
