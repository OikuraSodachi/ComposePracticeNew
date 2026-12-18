package com.todokanai.composepracticenew.repository

interface ConnectionLossNoticeReporter {
    fun connectedSessionLost()

    fun connectionStarted()
}
