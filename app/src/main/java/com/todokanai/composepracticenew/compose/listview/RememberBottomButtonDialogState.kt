package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.BottomButtonDialogState
import com.todokanai.composepracticenew.viewmodel.BottomButtonDialogViewModel

@Composable
fun rememberBottomButtonDialogState(): BottomButtonDialogState = rememberScreenDialogState(hiltViewModel<BottomButtonDialogViewModel>().state)
