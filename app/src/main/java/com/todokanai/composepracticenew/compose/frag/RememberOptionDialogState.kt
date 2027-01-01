package com.todokanai.composepracticenew.compose.frag

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.OptionDialogState
import com.todokanai.composepracticenew.viewmodel.OptionDialogViewModel

@Composable
fun rememberOptionDialogState(): OptionDialogState = rememberScreenDialogState(hiltViewModel<OptionDialogViewModel>().state)
