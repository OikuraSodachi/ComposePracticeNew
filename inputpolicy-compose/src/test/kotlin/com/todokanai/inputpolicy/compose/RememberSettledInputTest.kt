package com.todokanai.inputpolicy.compose

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RememberSettledInputTest {

    @Test
    fun `대상을 구성한 다음 프레임부터 더블탭 간격이 지나야 입력을 받는다`() = settleTest { harness ->
        assertEquals(0, harness.tap())
        // 다음 프레임 전에는 간격보다 오래 지나도 막는다 — 간격은 구성한 다음 프레임부터 잰다
        harness.elapse(DOUBLE_TAP_TIMEOUT + 1)
        assertEquals(0, harness.tap())

        harness.frame()
        harness.elapse(DOUBLE_TAP_TIMEOUT - 1)
        assertEquals(0, harness.tap())

        harness.elapse(2)
        assertEquals(1, harness.tap())
    }

    @Test
    fun `대상이 바뀌면 다시 막고 더블탭 간격이 지나야 받는다`() = settleTest { harness ->
        harness.settle()

        harness.key.value = 2
        harness.recompose()

        assertEquals(0, harness.tap())
        // 바뀐 대상을 구성한 다음 프레임 전에는 간격보다 오래 지나도 막는다
        harness.elapse(DOUBLE_TAP_TIMEOUT + 1)
        assertEquals(0, harness.tap())
        harness.settle()
        assertEquals(1, harness.tap())
    }

    @Test
    fun `같은 대상으로 다시 구성되면 받는 상태를 유지한다`() = settleTest { harness ->
        harness.settle()
        val before = harness.input

        harness.unrelated.value++
        harness.recompose()

        assertSame(before, harness.input)
        assertEquals(1, harness.tap())
    }

    private fun settleTest(block: (Harness) -> Unit) = runTest {
        val harness = Harness(this, key = 1)
        try {
            block(harness)
        } finally {
            harness.dispose()
        }
    }

    private class Harness(private val scope: TestScope, key: Int) {
        private val clock = BroadcastFrameClock()
        private val recomposer = Recomposer(scope.coroutineContext + clock)
        val key: MutableState<Int> = mutableStateOf(key)
        val unrelated: MutableState<Int> = mutableStateOf(0)
        lateinit var input: SettledInput
        private var frameNanos = 0L
        private val composition = Composition(UnitApplier, recomposer)

        init {
            scope.launch(clock) { recomposer.runRecomposeAndApplyChanges() }
            composition.setContent {
                CompositionLocalProvider(LocalViewConfiguration provides FakeViewConfiguration) {
                    unrelated.value
                    input = rememberSettledInput(this.key.value)
                }
            }
            scope.runCurrent()
        }

        fun frame() {
            frameNanos += FRAME_NANOS
            clock.sendFrame(frameNanos)
            scope.runCurrent()
        }

        fun recompose() {
            Snapshot.sendApplyNotifications()
            scope.runCurrent()
            frame()
        }

        fun elapse(millis: Long) {
            scope.advanceTimeBy(millis)
            scope.runCurrent()
        }

        fun settle() {
            frame()
            elapse(DOUBLE_TAP_TIMEOUT + 1)
        }

        fun tap(): Int {
            var runs = 0
            input.run { runs++ }
            return runs
        }

        fun dispose() {
            composition.dispose()
            recomposer.cancel()
        }
    }

    private object UnitApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    private object FakeViewConfiguration : ViewConfiguration {
        override val longPressTimeoutMillis = 400L
        override val doubleTapTimeoutMillis = DOUBLE_TAP_TIMEOUT
        override val doubleTapMinTimeMillis = 40L
        override val touchSlop = 8f
    }

    private companion object {
        const val DOUBLE_TAP_TIMEOUT = 300L
        const val FRAME_NANOS = 16_000_000L
    }
}
