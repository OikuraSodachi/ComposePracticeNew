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

/** [rememberSettledInput]이 대상이 바뀐 뒤 다음 프레임부터 더블탭 간격이 지나야 입력을 받고, 같은 대상이면 받는 상태를 유지하는지 검증하는 단위 테스트. Compose 런타임이 android.os.Trace를 부르므로 Robolectric에서 실행한다. */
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

    /**
     * 대상 1을 구성한 [Harness]로 [block]을 실행하고, 단언이 실패해도 컴포지션과 Recomposer를 닫는다.
     * @param block 검증할 내용
     */
    private fun settleTest(block: (Harness) -> Unit) = runTest {
        val harness = Harness(this, key = 1)
        try {
            block(harness)
        } finally {
            harness.dispose()
        }
    }

    /**
     * 테스트 frame clock으로 [rememberSettledInput]을 구성하고 프레임·시간을 직접 진행하는 도구.
     * @param scope 가상 시간을 가진 테스트 scope
     * @param key 처음 보일 대상의 식별자
     */
    private class Harness(private val scope: TestScope, key: Int) {
        /** 테스트가 직접 보내는 frame clock. */
        private val clock = BroadcastFrameClock()
        /** 테스트 scope 위에서 도는 Recomposer. */
        private val recomposer = Recomposer(scope.coroutineContext + clock)
        /** 지금 보이는 대상의 식별자. */
        val key: MutableState<Int> = mutableStateOf(key)
        /** 대상과 무관하게 다시 구성을 일으키는 값. */
        val unrelated: MutableState<Int> = mutableStateOf(0)
        /** 마지막 구성이 돌려준 입력 문. */
        lateinit var input: SettledInput
        /** 다음에 보낼 프레임 시각(나노초). */
        private var frameNanos = 0L
        /** 테스트용 컴포지션. */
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

        /** 프레임 하나를 보내고 그 프레임에서 할 일을 실행한다. */
        fun frame() {
            frameNanos += FRAME_NANOS
            clock.sendFrame(frameNanos)
            scope.runCurrent()
        }

        /** 바뀐 상태를 알리고 프레임을 보내 다시 구성한다. */
        fun recompose() {
            Snapshot.sendApplyNotifications()
            scope.runCurrent()
            frame()
        }

        /**
         * 프레임 없이 가상 시간만 [millis]만큼 진행하고 그 시간에 할 일을 실행한다.
         * @param millis 진행할 시간(밀리초)
         */
        fun elapse(millis: Long) {
            scope.advanceTimeBy(millis)
            scope.runCurrent()
        }

        /** 다음 프레임을 보내고 더블탭 간격을 지나 입력을 받게 한다. */
        fun settle() {
            frame()
            elapse(DOUBLE_TAP_TIMEOUT + 1)
        }

        /**
         * 지금 입력 문으로 한 번 탭한다.
         * @return 탭이 처리됐으면 1, 버려졌으면 0
         */
        fun tap(): Int {
            var runs = 0
            input.run { runs++ }
            return runs
        }

        /** 컴포지션과 Recomposer를 닫는다. */
        fun dispose() {
            composition.dispose()
            recomposer.cancel()
        }
    }

    /** 노드를 만들지 않는 컴포지션용 applier. */
    private object UnitApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    /** 더블탭 간격만 정한 테스트용 ViewConfiguration. */
    private object FakeViewConfiguration : ViewConfiguration {
        override val longPressTimeoutMillis = 400L
        override val doubleTapTimeoutMillis = DOUBLE_TAP_TIMEOUT
        override val doubleTapMinTimeMillis = 40L
        override val touchSlop = 8f
    }

    private companion object {
        /** 테스트의 더블탭 간격(밀리초). */
        const val DOUBLE_TAP_TIMEOUT = 300L
        /** 테스트 프레임 간격(나노초). */
        const val FRAME_NANOS = 16_000_000L
    }
}
