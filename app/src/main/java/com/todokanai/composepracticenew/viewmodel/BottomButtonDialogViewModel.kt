package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import com.todokanai.composepracticenew.compose.listview.BottomButtonDialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class BottomButtonDialogViewModel @Inject constructor() : ViewModel() {
    val state = BottomButtonDialogState()
}
