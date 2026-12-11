package com.todokanai.composepracticenew.ui.model

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** 문자열 리소스와 그 인자로 두어, Context가 있는 곳(화면·알림)에서 그때의 언어로 만든다. */
sealed interface UiText {

    data class Resource(@StringRes val resId: Int, val args: List<Any> = emptyList()) : UiText

    data class Raw(val text: String) : UiText

    fun resolve(context: Context): String = when (this) {
        is Raw -> text
        is Resource -> context.getString(resId, *args.map { if (it is UiText) it.resolve(context) else it }.toTypedArray())
    }
}

@Composable
fun UiText.asString(): String = resolve(LocalContext.current)
