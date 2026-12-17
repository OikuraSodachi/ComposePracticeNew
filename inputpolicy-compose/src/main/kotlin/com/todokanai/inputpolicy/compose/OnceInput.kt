package com.todokanai.inputpolicy.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember

/**
 * Once 프리셋: 이 객체가 살아 있는 동안 처음 입력만 처리한다. [run]은 한 스레드에서만 부른다.
 * 계약은 inputpolicy README의 프리셋 고르기·프리셋별 계약 절.
 */
@Stable
class OnceInput internal constructor() {

    private var isConsumed = false

    /** 같은 프레임의 두 번째 클릭과 [action] 안의 재진입도 버린다. */
    fun run(action: () -> Unit) {
        if (isConsumed) return
        isConsumed = true
        action()
    }
}

@Composable
fun rememberOnceInput(): OnceInput = remember { OnceInput() }
