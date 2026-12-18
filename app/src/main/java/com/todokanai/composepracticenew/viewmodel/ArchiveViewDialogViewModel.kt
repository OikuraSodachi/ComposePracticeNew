package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import com.todokanai.composepracticenew.compose.frag.ArchiveViewDialogState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class ArchiveViewDialogViewModel @Inject constructor() : ViewModel() {
    val state = ArchiveViewDialogState()
}
