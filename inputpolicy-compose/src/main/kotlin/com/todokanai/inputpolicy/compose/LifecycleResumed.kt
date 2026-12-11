package com.todokanai.inputpolicy.compose

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

/**
 * DropUnlessResumed 프리셋의 처리 시점 판정: 이 화면이 입력을 받는 중인지(Lifecycle이 RESUMED).
 * 판정 시점과 지원 범위는 inputpolicy README의 DropUnlessResumed의 판정 시점 절.
 */
// 이름을 isResumed로 두지 않는다 — Fragment의 멤버 isResumed에 가려져 Fragment 안에서 경고 없이 다른 판정으로 이어지지 않도록
val LifecycleOwner.isLifecycleResumed: Boolean
    get() = lifecycle.currentState == Lifecycle.State.RESUMED
