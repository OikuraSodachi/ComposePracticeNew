package com.todokanai.composepracticenew.service

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.operation.OperationProtection
import kotlinx.coroutines.CompletableDeferred
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FileOperationProtection @Inject constructor(
    private val controller: FileOperationServiceController
) : OperationProtection {

    /** 요청 id 발급과 대기 목록을 지키는 잠금. 요청은 작업 스레드에서, 결과는 메인 스레드에서 온다. */
    private val lock = Any()

    /** 마지막으로 발급한 요청 id. [lock] 안에서만 읽고 쓴다. */
    private var lastRequestId = 0

    /** 결과를 기다리는 요청. [lock] 안에서만 읽고 쓴다. */
    private val pending = mutableMapOf<Int, CompletableDeferred<Boolean>>()

    override suspend fun acquire(): IoResult<Unit> =
        if (requestForeground()) IoResult.Done else IoResult.ItemFailed(FailureReason.ProtectionRefused)

    fun report(requestId: Int, granted: Boolean) {
        synchronized(lock) { pending[requestId] }?.complete(granted)
    }

    private suspend fun requestForeground(): Boolean {
        val result = CompletableDeferred<Boolean>()
        // 실행 중인 서비스를 믿지 않고 매번 요청한다 — 그 서비스가 이전 요청 기준으로 멈추는 중일 수 있고, 새 요청이 전달되면 그 멈춤은 일어나지 않는다
        val requestId = synchronized(lock) { (++lastRequestId).also { pending[it] = result } }
        try {
            if (!controller.start(requestId)) return false
            // 받아들여진 시작 요청은 시스템이 몇 초 안에 서비스에 전달하므로(전달하지 못하면 시스템이 앱을 종료한다) 끝없이 기다리지 않는다
            return result.await()
        } finally {
            synchronized(lock) { pending.remove(requestId) }
        }
    }
}
