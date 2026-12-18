package com.todokanai.composepracticenew.data.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import java.io.IOException

internal class FakePreferencesDataStore(
    initial: Preferences,
    private var failingReads: Int = 0,
    private val readError: Throwable = IOException("read"),
    private val writeError: Throwable? = null,
    private var failingWrites: Int = 0,
    private val writeDelays: MutableList<Long> = mutableListOf()
) : DataStore<Preferences> {
    val state = MutableStateFlow(initial)
    var writeCount = 0
        private set

    private val activeCollectionFailures = MutableStateFlow(0)

    fun failActiveCollections(nextReads: Int) {
        failingReads = nextReads
        activeCollectionFailures.value++
    }

    override val data: Flow<Preferences> = flow {
        if (failingReads > 0) {
            failingReads--
            throw readError
        }
        val failuresAtStart = activeCollectionFailures.value
        state.combine(activeCollectionFailures) { value, failures ->
            if (failures != failuresAtStart) throw readError
            value
        }.collect { emit(it) }
    }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
        writeCount++
        writeDelays.removeFirstOrNull()?.let { delay(it) }
        writeError?.let { throw it }
        if (failingWrites > 0) {
            failingWrites--
            throw IOException("write")
        }
        return transform(state.value).also { state.value = it }
    }
}
