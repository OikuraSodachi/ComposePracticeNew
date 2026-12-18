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

    private val lock = Any()

    private var lastRequestId = 0

    private val pending = mutableMapOf<Int, CompletableDeferred<Boolean>>()

    override suspend fun acquire(): IoResult<Unit> =
        if (requestForeground()) IoResult.Done else IoResult.ItemFailed(FailureReason.ProtectionRefused)

    fun report(requestId: Int, granted: Boolean) {
        synchronized(lock) { pending[requestId] }?.complete(granted)
    }

    private suspend fun requestForeground(): Boolean {
        val result = CompletableDeferred<Boolean>()
        val requestId = synchronized(lock) { (++lastRequestId).also { pending[it] = result } }
        try {
            if (!controller.start(requestId)) return false
            return result.await()
        } finally {
            synchronized(lock) { pending.remove(requestId) }
        }
    }
}
