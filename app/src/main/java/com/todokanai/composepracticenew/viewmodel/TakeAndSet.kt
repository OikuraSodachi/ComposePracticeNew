package com.todokanai.composepracticenew.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow

internal inline fun <S, T : Any> MutableStateFlow<S>.takeAndSet(next: S, pick: (S) -> T?): T? {
    while (true) {
        val current = value
        val picked = pick(current) ?: return null
        if (compareAndSet(current, next)) return picked
    }
}
