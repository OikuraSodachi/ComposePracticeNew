package com.todokanai.composepracticenew.tools

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PendingRequest<T : Any> {
    private val _request = MutableStateFlow<T?>(null)

    val request: StateFlow<T?> = _request.asStateFlow()

    fun post(request: T) {
        _request.value = request
    }

    fun consume(request: T) {
        _request.compareAndSet(request, null)
    }

    fun clear() {
        _request.value = null
    }
}
