package com.todokanai.composepracticenew.compose.dialog

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.todokanai.composepracticenew.viewmodel.ScreenDialogState
import com.todokanai.composepracticenew.viewmodel.ScreenDialogViewModel

@Composable
inline fun <reified T : ScreenDialogState> rememberScreenDialogState(noinline create: () -> T): T =
    rememberScreenDialogState(hiltViewModel<ScreenDialogViewModel>().stateOf(T::class.java, create))

@Composable
fun <T : ScreenDialogState> rememberScreenDialogState(state: T): T {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(state) {
        onDispose {
            if (activity?.isChangingConfigurations != true) state.dismissAll()
        }
    }
    return state
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
