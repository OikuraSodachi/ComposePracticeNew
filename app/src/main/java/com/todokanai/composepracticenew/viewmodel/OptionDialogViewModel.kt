package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import com.todokanai.composepracticenew.compose.frag.OptionDialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class OptionDialogViewModel @Inject constructor() : ViewModel() {
    val state = OptionDialogState()
}
