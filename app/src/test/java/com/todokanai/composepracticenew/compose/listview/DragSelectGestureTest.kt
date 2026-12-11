package com.todokanai.composepracticenew.compose.listview

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.ui.model.DragSelection
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * [dragSelectGesture]가 드래그를 시작한 뒤에는 손을 뗄 때까지 입력을 독점하는지 검증한다 — 시작한 항목이 사라져 범위 갱신을 멈춘 뒤에도.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class DragSelectGestureTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `시작한 항목이 사라져도 손을 뗄 때까지 목록이 스크롤되지 않고 행의 탭도 불리지 않는다`() {
        val rows = mutableStateListOf(*Array(ROW_COUNT) { it })
        val clicks = mutableListOf<Int>()
        val listState = LazyListState()
        composeRule.setContent {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .testTag(LIST_TAG)
                    .height(500.dp)
                    .dragSelectGesture(listState, rows, keyOf = { it }, startSelection = { DragSelection.fresh { it } }, onReplaceSelection = {})
            ) {
                items(rows, key = { it }) { row ->
                    Box(Modifier.fillMaxWidth().height(ROW_HEIGHT).clickable { clicks += row })
                }
            }
        }
        // 드래그 중에는 자동 스크롤 루프가 계속 돌아 시계를 저절로 진행하면 멈추지 않으므로, 손으로 진행한다
        composeRule.mainClock.autoAdvance = false
        val px = { dp: Float -> with(composeRule.density) { dp.dp.toPx() } }

        composeRule.onNodeWithTag(LIST_TAG).performTouchInput { down(Offset(px(10f), px(175f))) }
        composeRule.mainClock.advanceTimeBy(LONG_PRESS_MILLIS)
        rows.remove(3)
        composeRule.mainClock.advanceTimeBy(FRAME_MILLIS)
        composeRule.onNodeWithTag(LIST_TAG).performTouchInput { moveTo(Offset(px(10f), px(120f))) }
        composeRule.mainClock.advanceTimeBy(FRAME_MILLIS)
        composeRule.onNodeWithTag(LIST_TAG).performTouchInput { moveTo(Offset(px(10f), px(100f))) }
        composeRule.mainClock.advanceTimeBy(FRAME_MILLIS)
        composeRule.onNodeWithTag(LIST_TAG).performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(FRAME_MILLIS)

        assertEquals(0 to 0, listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset)
        assertEquals(emptyList<Int>(), clicks)
    }

    private companion object {
        const val LIST_TAG = "list"
        const val ROW_COUNT = 20
        val ROW_HEIGHT = 50.dp
        /** 시스템 길게 누르기 시간보다 넉넉히 긴 시간. */
        const val LONG_PRESS_MILLIS = 1_000L
        const val FRAME_MILLIS = 32L
    }
}
