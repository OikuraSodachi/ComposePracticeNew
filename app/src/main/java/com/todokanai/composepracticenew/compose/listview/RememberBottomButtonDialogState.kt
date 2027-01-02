package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.BottomButtonDialogState

@Composable
fun rememberBottomButtonDialogState(): BottomButtonDialogState = rememberScreenDialogState(::BottomButtonDialogState)
