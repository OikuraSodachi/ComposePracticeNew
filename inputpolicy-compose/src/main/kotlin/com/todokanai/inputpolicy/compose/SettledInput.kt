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
 * 한 대상을 처리하면 같은 자리에 같은 버튼으로 다음 대상이 바로 뜨는 UI(차례로 묻는 확인 창)에서, 앞 대상에 대한 연타의 두 번째 탭이 사용자가 아직 보지 못한 다음 대상에 적용되지 않도록 쓴다.
 * 화면이 바뀌기 전에 들어온 탭은 막지 못하므로, 처리 명령에는 사용자가 본 대상(id)을 함께 넘겨 이미 처리한 대상이면 버리게 한다.
 * [run]은 이 컴포지션이 도는 스레드(보통 메인)에서 부른다 — 받기 시작했다는 표시는 그 컴포지션의 효과(LaunchedEffect)가 세우며 동기화하지 않으므로, 다른 스레드에서는 바뀐 값을 늦게 볼 수 있다.
 * 앱이 그린 뒤 화면 표시가 더블탭 간격보다 늦어지는 경우(렌더링·합성 정지)는 막지 못한다 — 탭 순간 표시된 프레임을 앱이 알 수 없는 플랫폼 한계다(inputpolicy README의 Settle 절).
 * [Stable]인 이유: 컴파일러는 private var 때문에 불안정으로 추론하지만, 상태를 공개하지 않고(공개 프로퍼티도, 상태를 돌려주는 공개 함수도 없다) equals가 인스턴스 동일성이라 Stable 계약을 지킨다 — strong skipping을 켜지 않은 프로젝트에서도 파라미터로 넘길 때 리컴포지션을 건너뛰도록. 상태를 공개하는 API를 더하려면 그 상태를 snapshot State로 되돌린다.
 */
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
 * [key]의 대상을 보이는 동안 쓰는 [SettledInput]을 만든다. [key]가 바뀌면 새로 만들어, 바뀐 대상을 구성한 다음 프레임부터 더블탭 간격이 지날 때까지 입력을 버린다(바뀐 대상을 구성한 순간부터 버리므로, 막는 시간은 구성한 프레임 + 1프레임 + 간격이다).
 * 간격은 Compose가 더블탭을 판정하는 값(`LocalViewConfiguration.doubleTapTimeoutMillis`)이다 — 시스템이 앞 탭에 이어진 두 번째 탭으로 보는 범위를 모두 막고, 그보다 늦은 탭은 별개의 입력으로 받는다.
 * 지원 범위: 대상을 구성한 프레임에 바로 화면에 보이는 자리에 쓴다. 시간은 보이는지와 상관없이 구성한 다음 프레임부터 흐르므로, 미리 구성되는 자리(LazyList prefetch 등 precompose — 놓이지 않아도 시간이 흐르는 것을 확인했다)나
 * 대상이 서서히 나타나는 전환 애니메이션 안에서는 대상이 (다) 보이기 전에 간격이 지날 수 있어 범위 밖이다.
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
