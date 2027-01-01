package com.todokanai.composepracticenew.data.notice

interface ConnectionLossNoticeReporter {
    fun connectedSessionLost()

    fun connectionStarted()
}
