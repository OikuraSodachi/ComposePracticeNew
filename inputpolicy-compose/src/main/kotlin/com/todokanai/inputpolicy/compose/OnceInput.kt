package com.todokanai.inputpolicy.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * Once 프리셋: 처음 입력만 처리하고, 이 객체가 살아 있는 동안 다시 받지 않는 입력 문.
 * 누르면 그 UI가 닫히는 확인 버튼처럼, 닫히기(dispose) 전의 연타로 처리가 중복 실행되면 안 되는 입력에 쓴다. 다시 받으려면 새 인스턴스를 만든다.
 */
// TODO: recomposition 최적화 관련 검증 필요 — @Stable 없이 컴파일러가 이 클래스를 안정 타입으로 추론하는지(strong skipping을 켜지 않은 프로젝트에서 파라미터로 넘길 때 리컴포지션을 건너뛰는지) 안정성 리포트로 확인한다
class OnceInput internal constructor() {

    /** 입력을 이미 처리했는지. 버튼을 비활성으로 그리는 데 쓴다. */
    var isConsumed by mutableStateOf(false)
        private set

    /**
     * 아직 처리하지 않았으면 처리한 것으로 표시하고 [action]을 실행한다. 이미 처리했으면 아무것도 하지 않는다.
     * 표시는 [action]보다 먼저 세운다 — 상태 쓰기는 리컴포지션 전에도 즉시 보여, 같은 프레임의 두 번째 클릭도 걸러진다.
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
