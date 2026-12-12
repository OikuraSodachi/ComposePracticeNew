package com.todokanai.composepracticenew.repository

interface ConnectionLossNoticeReporter {
    fun connectedSessionLost()

    /** 새 연결을 시작할 때 부른다. 아직 다 알리지 않은 끊김을 뺀다 — 새 연결이 끊긴 것으로 보이지 않도록. */
    fun connectionStarted()
}
