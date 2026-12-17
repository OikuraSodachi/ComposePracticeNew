package com.todokanai.inputpolicy.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.delay

/**
 * Settle 프리셋: 보여 주는 대상이 바뀐 뒤 시스템 더블탭 간격이 지날 때까지 입력을 버린다. [run]은 그 컴포지션이 도는 스레드에서 부른다.
 * 함께 쓸 막기와 계약은 inputpolicy README의 Settle·프리셋별 계약 절.
 */
@Stable
class SettledInput internal constructor() {

    private var isSettled = false

    internal fun settle() {
        isSettled = true
    }

    fun run(action: () -> Unit) {
        if (isSettled) action()
    }
}

/**
 * [key](보여 주는 대상의 식별자)가 바뀌면 입력을 다시 버리기 시작한다.
 * 입력을 버리는 기간, 지원 범위와 알려진 한계는 inputpolicy README의 Settle 절.
 */
@Composable
fun rememberSettledInput(key: Any?): SettledInput {
    val input = remember(key) { SettledInput() }
    val timeoutMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis
    LaunchedEffect(input) {
        withFrameMillis { }
        delay(timeoutMillis)
        input.settle()
    }
    return input
}
