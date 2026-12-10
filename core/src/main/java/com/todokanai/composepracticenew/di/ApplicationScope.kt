package com.todokanai.composepracticenew.di

import javax.inject.Qualifier

/**
 * 앱 생명주기와 동일한 범위를 가지는 CoroutineScope 주입을 식별하는 한정자.
 * 이 scope에는 예외 핸들러가 없어, `launch`한 작업의 잡히지 않은 예외는 프로세스를 끝낸다.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope
