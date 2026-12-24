package com.todokanai.composepracticenew.operation

import com.todokanai.composepracticenew.model.IoResult

interface OperationProtection {
    /**
     * 보호를 받거나 거부될 때까지 기다린다.
     * 보호는 시스템의 실행 시간 한도까지이며, 한도 이후의 보호는 지원 범위 밖이다.
     * @return 보호를 받았으면 [IoResult.Done], 거부됐으면 [com.todokanai.composepracticenew.model.FailureReason.ProtectionRefused] 실패
     */
    suspend fun acquire(): IoResult<Unit>
}
