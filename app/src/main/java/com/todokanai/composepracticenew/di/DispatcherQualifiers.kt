package com.todokanai.composepracticenew.di

import javax.inject.Qualifier

/** CPU 작업(정렬·포맷)을 메인 스레드 밖에서 돌릴 CoroutineDispatcher 주입을 식별하는 한정자. 테스트는 테스트 디스패처를 넘긴다. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

/** 막히는 입출력을 메인 스레드 밖에서 돌릴 CoroutineDispatcher 주입을 식별하는 한정자. 테스트는 테스트 디스패처를 넘긴다. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
