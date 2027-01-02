package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.ArchiveViewDialogState

@Composable
fun rememberArchiveViewDialogState(): ArchiveViewDialogState = rememberScreenDialogState(::ArchiveViewDialogState)
