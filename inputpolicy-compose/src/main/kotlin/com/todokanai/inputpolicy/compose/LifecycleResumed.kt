package com.todokanai.inputpolicy.compose

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

/**
 * DropUnlessResumed 프리셋의 처리 시점 판정: 이 화면이 입력을 받는 중인지(Lifecycle이 RESUMED).
 * 사용자 입력으로 화면을 떠나는 이동(`navigate`·`popBackStack`)은 실행하기 직전에 이 값을 확인하고, false면 버린다.
 * Navigation Compose는 `navigate()`·`popBackStack()` 안에서 떠나는 back stack entry를 곧바로 RESUMED 밖으로 내리므로, 연타한 두 번째 이동이 버려진다.
 * 화면 전환 애니메이션 동안에도 entry는 RESUMED가 아니어서 그 사이의 입력도 버려진다.
 * 클릭에서 바로 이동하면 클릭 시점에 판정하는 공식 `androidx.lifecycle.compose.dropUnlessResumed`로 감싼다.
 * 클릭과 이동 사이에 ViewModel 처리·비동기 처리가 끼면 클릭 시점 판정으로는 막을 수 없으므로, 이동을 실행하는 곳에서 이 값을 확인한다.
 * 지원 범위: 판정 대상은 이동하는 destination의 Navigation Compose back stack entry다. Fragment 전환은 트랜잭션이 나중에 실행되어
 * 이동을 부른 직후에도 Fragment가 RESUMED로 남을 수 있으므로 범위 밖이다. 이름을 `isResumed`로 두지 않는다 — Fragment의 멤버 `isResumed`에 가려져
 * Fragment 안에서 경고 없이 다른 판정으로 이어지지 않도록.
 */
val LifecycleOwner.isLifecycleResumed: Boolean
    get() = lifecycle.currentState == Lifecycle.State.RESUMED
