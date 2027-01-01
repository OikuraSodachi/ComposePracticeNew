package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class RemoteBottomButtonDialogViewModel @Inject constructor() : ViewModel() {
    val state = RemoteBottomButtonDialogState()
}
