package com.todokanai.inputpolicy.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember

/**
 * Once 프리셋: 처음 입력만 처리하고, 이 객체가 살아 있는 동안 다시 받지 않는 입력 문.
 * 누르면 그 UI가 닫히는 확인 버튼처럼, 닫히기(dispose) 전의 연타로 처리가 중복 실행되면 안 되는 입력에 쓴다. 이 객체로는 다시 받지 않는다([rememberOnceInput]은 컴포지션에 다시 들어올 때 새로 만든다).
 * [run]은 한 스레드(보통 메인, 곧 이 컴포지션이 도는 스레드)에서만 부른다 — 확인과 표시가 원자적이지 않아, 여러 스레드에서 부르면 처리가 두 번 실행될 수 있다(스레드 안전한 프리셋은 ExhaustLauncher·LatestLauncher).
 * [Stable]인 이유: 컴파일러는 private var 때문에 불안정으로 추론하지만, 상태를 공개하지 않고(공개 프로퍼티도, 상태를 돌려주는 공개 함수도 없다) equals가 인스턴스 동일성이라 Stable 계약을 지킨다 — strong skipping을 켜지 않은 프로젝트에서도 파라미터로 넘길 때 리컴포지션을 건너뛰도록. 상태를 공개하는 API를 더하려면 그 상태를 snapshot State로 되돌린다.
 */
@Stable
class OnceInput internal constructor() {

    /** 입력을 이미 처리했는지. 입력을 거르는 데만 쓰므로 화면에 알리지 않는다. */
    private var isConsumed = false

    /**
     * 아직 처리하지 않았으면 처리한 것으로 표시하고 [action]을 실행한다. 이미 처리했으면 아무것도 하지 않는다.
     * 표시는 [action]보다 먼저 세운다 — 리컴포지션을 기다리지 않으므로 같은 프레임의 두 번째 클릭도, [action] 안에서 다시 들어온 입력도 걸러진다.
     * @param action 처리할 동작
     */
    fun run(action: () -> Unit) {
        if (isConsumed) return
        isConsumed = true
        action()
    }
}

/**
 * 컴포지션에 묶인 [OnceInput]을 만든다. 이 컴포저블이 컴포지션에 있는 동안 입력을 한 번만 처리한다.
 * @return 이 컴포지션 위치의 [OnceInput]
 */
@Composable
fun rememberOnceInput(): OnceInput = remember { OnceInput() }
