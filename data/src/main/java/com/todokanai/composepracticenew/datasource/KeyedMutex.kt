package com.todokanai.composepracticenew.datasource

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class KeyedMutex {

    private class Entry(val mutex: Mutex = Mutex()) {
        var holdersAndWaiters = 0
    }

    private val entries = HashMap<String, Entry>()

    suspend fun <T> withLock(key: String, block: suspend () -> T): T {
        val entry = synchronized(entries) { entries.getOrPut(key) { Entry() }.also { it.holdersAndWaiters++ } }
        try {
            return entry.mutex.withLock { block() }
        } finally {
            synchronized(entries) { if (--entry.holdersAndWaiters == 0) entries.remove(key) }
        }
    }
}
