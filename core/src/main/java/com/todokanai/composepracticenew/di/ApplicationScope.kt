package com.todokanai.composepracticenew.di

import javax.inject.Qualifier

/** 이 scope에는 예외 처리기가 없어, `launch`한 작업의 잡히지 않은 예외는 프로세스를 끝낸다. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
