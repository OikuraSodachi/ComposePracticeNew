package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.ArchiveViewDialogState
import com.todokanai.composepracticenew.viewmodel.ArchiveViewDialogViewModel

@Composable
fun rememberArchiveViewDialogState(): ArchiveViewDialogState = rememberScreenDialogState(hiltViewModel<ArchiveViewDialogViewModel>().state)
