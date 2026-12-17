package com.todokanai.inputpolicy.compose

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class LifecycleResumedTest {

    private class TestOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun `RESUMED일 때만 입력을 받는다`() {
        val owner = TestOwner()
        val states = listOf(Lifecycle.State.CREATED, Lifecycle.State.STARTED, Lifecycle.State.RESUMED, Lifecycle.State.STARTED)

        val results = states.map { state ->
            owner.registry.currentState = state
            owner.isLifecycleResumed
        }

        assertEquals(listOf(false, false, true, false), results)
    }
}
