package com.todokanai.composepracticenew.data.progress

import com.todokanai.composepracticenew.model.ByteAmount

internal interface ProgressCounting {

    /**
     * 시작 보고도 이 계산 방식의 형식을 따르도록 — 크기를 모르는 작업이 0%로 시작하지 않도록.
     */
    fun startReading(): ByteAmount

    fun onFileStarted()

    /** 누적 바이트는 트래커가 한 곳에서 세어 넘긴다 — 계산 방식마다 따로 세지 않도록. */
    fun onBytes(bytes: Long, writtenBytes: Long, fileBytes: Long?): ByteAmount?

    fun currentReading(writtenBytes: Long): ByteAmount?

    fun onFileCompleted(fileBytes: Long?): ByteAmount?

    fun completedBytes(writtenBytes: Long): Long
}
