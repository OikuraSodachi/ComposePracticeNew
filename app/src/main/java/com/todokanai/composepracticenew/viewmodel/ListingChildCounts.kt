package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

class ListingChildCounts(
    private val countChildren: suspend (FileHolderItem) -> IoResult<Int>,
    private val permits: Semaphore,
    private val scope: CoroutineScope
) {

    private val results = mutableMapOf<String, ChildCountInfo>()

    private val inFlight = mutableMapOf<String, Counting>()

    private val reading = mutableSetOf<String>()

    fun currentOf(directory: FileHolderItem): ChildCountInfo = results[directory.path] ?: ChildCountInfo.Loading

    fun countOf(directory: FileHolderItem): Flow<ChildCountInfo> = flow {
        val counted = results[directory.path]
        if (counted != null) {
            emit(counted)
            return@flow
        }
        val counting = inFlight.getOrPut(directory.path) { Counting(scope.async(start = CoroutineStart.LAZY) { count(directory) }) }
        counting.subscribers++
        val count = try {
            counting.result.await()
        } finally {
            leave(directory.path, counting)
        }
        emit(count)
    }

    private suspend fun count(directory: FileHolderItem): ChildCountInfo {
        val count = permits.withPermit {
            reading += directory.path
            ChildCountInfo.from(countChildren(directory))
        }
        results[directory.path] = count
        inFlight.remove(directory.path)
        reading -= directory.path
        return count
    }

    private fun leave(path: String, counting: Counting) {
        counting.subscribers--
        if (counting.subscribers > 0 || path in reading || counting.result.isCompleted) return
        counting.result.cancel()
        inFlight.remove(path)
    }

    private class Counting(val result: Deferred<ChildCountInfo>) {
        var subscribers = 0
    }
}
