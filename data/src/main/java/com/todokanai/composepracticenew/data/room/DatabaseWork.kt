package com.todokanai.composepracticenew.data.room

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import java.util.concurrent.Executor

class DatabaseWork(private val executor: Executor) : Executor {

    private val starting = Any()
    private val unfinished = MutableStateFlow(0)

    override fun execute(command: Runnable) {
        synchronized(starting) { unfinished.update { it + 1 } }
        executor.execute {
            try {
                command.run()
            } finally {
                unfinished.update { it - 1 }
            }
        }
    }

    suspend fun runWhenIdle(action: () -> Unit) {
        do {
            unfinished.first { it == 0 }
        } while (!runIfIdle(action))
    }

    private fun runIfIdle(action: () -> Unit): Boolean = synchronized(starting) {
        val idle = unfinished.value == 0
        if (idle) action()
        idle
    }
}
