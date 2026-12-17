package com.todokanai.composepracticenew.di

import javax.inject.Qualifier

/** 로컬 탐색 저장소와 경로·목록을 공유하지 않는 별도 인스턴스. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ArchivePickerNavigator
