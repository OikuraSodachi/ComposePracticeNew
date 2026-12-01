package com.todokanai.inputpolicy.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.delay

/**
 * Settle 프리셋: 보여 주는 대상이 바뀐 뒤 시스템 더블탭 간격이 지날 때까지 입력을 받지 않는 입력 문.
 * 화면이 바뀌기 전에 들어온 탭은 막지 못하므로, 처리 명령에 사용자가 본 대상(id)을 함께 넘기는 막기와 함께 쓴다(inputpolicy README의 Settle 절).
 * [run]은 이 컴포지션이 도는 스레드(보통 메인)에서 부른다 — 받기 시작했다는 표시는 그 컴포지션의 효과(LaunchedEffect)가 세우며 동기화하지 않으므로, 다른 스레드에서는 바뀐 값을 늦게 볼 수 있다.
 */
// Stable로 두는 이유는 OnceInput과 같다
@Stable
class SettledInput internal constructor() {

    /** 지금 대상을 보인 뒤 더블탭 간격이 지나 입력을 받는지. 입력을 거르는 데만 쓰므로 화면에 알리지 않는다. */
    private var isSettled = false

    /** 입력을 받기 시작한다. */
    internal fun settle() {
        isSettled = true
    }

    /**
     * 입력을 받는 중이면 [action]을 실행하고, 아니면 아무것도 하지 않는다.
     * @param action 처리할 동작
     */
    fun run(action: () -> Unit) {
        if (isSettled) action()
    }
}

/**
 * [key]의 대상을 보이는 동안 쓰는 [SettledInput]을 만든다. [key]가 바뀌면 새로 만들어, 바뀐 대상을 구성한 순간부터 그 대상을 그린 뒤 더블탭 간격(`LocalViewConfiguration.doubleTapTimeoutMillis`)이 지날 때까지 입력을 버린다.
 * 지원 범위와 알려진 한계는 inputpolicy README의 Settle 절.
 * @param key 보여 주는 대상의 식별자
 * @return [key]에 묶인 [SettledInput]
 */
@Composable
fun rememberSettledInput(key: Any?): SettledInput {
    // key가 바뀔 때만 새로 만든다 — 바뀐 대상은 다시 더블탭 간격을 기다려야 한다
    val input = remember(key) { SettledInput() }
    val timeoutMillis = LocalViewConfiguration.current.doubleTapTimeoutMillis
    // input이 바뀔 때마다 다시 센다 — 효과는 대상을 구성·그린 프레임의 apply 단계에서 시작하므로, withFrameMillis는 그 프레임이 끝난 뒤의 다음 프레임에 깨어나고 간격은 그때부터 잰다
    LaunchedEffect(input) {
        withFrameMillis { }
        delay(timeoutMillis)
        input.settle()
    }
    return input
}
