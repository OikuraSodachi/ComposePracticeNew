package com.todokanai.composepracticenew.di

import com.todokanai.composepracticenew.model.ArchiveFormat
import dagger.MapKey

@MapKey
annotation class ArchiveFormatKey(val value: ArchiveFormat)
