package com.todokanai.composepracticenew.di

import javax.inject.Qualifier

/**
 * 고르는 동안 폴더를 옮겨도 아래에 있는 로컬 목록의 경로·목록이 바뀌지 않도록 따로 둔다.
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ArchivePickerNavigator
