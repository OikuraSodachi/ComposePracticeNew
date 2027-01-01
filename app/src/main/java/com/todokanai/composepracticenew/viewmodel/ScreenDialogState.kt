package com.todokanai.composepracticenew.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.random.Random

abstract class ScreenDialogState {
    var openId by mutableStateOf(0L); private set

    protected fun beginOpening() { openId = Random.nextLong() }

    abstract fun dismissAll()
}
