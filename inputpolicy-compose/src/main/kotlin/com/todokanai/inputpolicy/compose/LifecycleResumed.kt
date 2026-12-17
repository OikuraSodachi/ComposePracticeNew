package com.todokanai.inputpolicy.compose

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner

/** DropUnlessResumed 프리셋의 판정. 판정 시점과 지원 범위는 inputpolicy README의 DropUnlessResumed의 판정 시점 절. */
val LifecycleOwner.isLifecycleResumed: Boolean
    get() = lifecycle.currentState == Lifecycle.State.RESUMED
