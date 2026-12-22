package com.todokanai.composepracticenew.data.room

import android.database.sqlite.SQLiteDatabaseCorruptException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class DatabaseCorruption {

    private val _detected = MutableStateFlow(false)
    val detected: StateFlow<Boolean> = _detected.asStateFlow()

    fun mark() {
        _detected.value = true
    }

    fun throwIfDetected() {
        if (detected.value) throw SQLiteDatabaseCorruptException("database was marked corrupt")
    }
}
