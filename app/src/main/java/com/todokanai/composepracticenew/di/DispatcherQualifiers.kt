package com.todokanai.composepracticenew.di

import javax.inject.Qualifier

/** 테스트는 테스트 디스패처를 넘긴다. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

/** 테스트는 테스트 디스패처를 넘긴다. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
