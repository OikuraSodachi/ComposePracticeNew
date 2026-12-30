package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.ByteAmount

internal interface ProgressCounting {

    fun startReading(): ByteAmount

    fun onFileStarted()

    fun onBytes(bytes: Long, writtenBytes: Long, fileBytes: Long?): ByteAmount?

    fun currentReading(writtenBytes: Long): ByteAmount?

    fun onFilePassedOver(fileBytes: Long, writtenBytes: Long): ByteAmount?

    fun onFileCompleted(fileBytes: Long?): ByteAmount?

    fun completedBytes(writtenBytes: Long): Long
}
