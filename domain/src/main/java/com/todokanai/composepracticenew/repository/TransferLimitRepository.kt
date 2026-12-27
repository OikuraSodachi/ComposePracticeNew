package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferRateLimit

interface TransferLimitRepository : TransferLimitReader {
    /** 상한은 같은 방향으로 진행 중인 원격 전송의 합계에 걸리며, 진행 중인 전송에도 적용된다. */
    fun save(direction: TransferDirection, limit: TransferRateLimit)
}
