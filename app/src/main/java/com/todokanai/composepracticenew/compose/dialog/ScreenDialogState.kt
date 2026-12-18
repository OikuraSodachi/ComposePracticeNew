package com.todokanai.composepracticenew.compose.dialog

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlin.random.Random

abstract class ScreenDialogState {
    var openId by mutableStateOf(0L); private set

    protected fun beginOpening() { openId = Random.nextLong() }

    abstract fun dismissAll()
}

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
