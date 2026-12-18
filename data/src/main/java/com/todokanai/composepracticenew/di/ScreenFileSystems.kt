package com.todokanai.composepracticenew.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class LocalScreenFileSystems

@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class RemoteScreenFileSystems
