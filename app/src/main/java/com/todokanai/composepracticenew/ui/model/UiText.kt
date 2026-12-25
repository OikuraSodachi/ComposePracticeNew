package com.todokanai.composepracticenew.ui.model

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

sealed interface UiText {

    data class Resource(@StringRes val resId: Int, val args: List<Any> = emptyList()) : UiText

    data class Raw(val text: String) : UiText

    data class Listed(val items: List<UiText>) : UiText

    fun resolve(context: Context): String = when (this) {
        is Raw -> text
        is Listed -> items.joinToString { it.resolve(context) }
        is Resource -> context.getString(resId, *args.map { if (it is UiText) it.resolve(context) else it }.toTypedArray())
    }
}

@Composable
fun UiText.asString(): String = resolve(LocalContext.current)
