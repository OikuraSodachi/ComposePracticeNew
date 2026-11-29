package com.todokanai.inputpolicy.compose

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

/** [isLifecycleResumed]가 RESUMED일 때만 true인지 검증하는 단위 테스트. */
class LifecycleResumedTest {

    /** 상태를 직접 옮길 수 있는 테스트용 LifecycleOwner. */
    private class TestOwner : LifecycleOwner {
        /** 메인 스레드 확인 없이 상태를 옮기는 생명주기. */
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
