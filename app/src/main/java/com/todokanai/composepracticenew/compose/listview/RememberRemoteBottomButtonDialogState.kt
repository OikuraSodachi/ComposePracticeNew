package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.compose.dialog.rememberScreenDialogState
import com.todokanai.composepracticenew.viewmodel.RemoteBottomButtonDialogState
import com.todokanai.composepracticenew.viewmodel.RemoteBottomButtonDialogViewModel

@Composable
fun rememberRemoteBottomButtonDialogState(): RemoteBottomButtonDialogState =
    rememberScreenDialogState(hiltViewModel<RemoteBottomButtonDialogViewModel>().state)
