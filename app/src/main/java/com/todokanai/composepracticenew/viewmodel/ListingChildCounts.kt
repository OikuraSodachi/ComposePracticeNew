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

/**
 * 목록 조회 결과 하나에 속한 폴더들의 하위 항목 수. 폴더 행이 구독할 때 세고, 센 결과는 이 목록이 표시되는 동안 다시 쓴다.
 * 새 조회 결과에는 새 인스턴스를 쓰므로 그 목록의 폴더는 다시 센다 —
 * 폴더의 수정 시각으로는 내용이 바뀌었는지 알 수 없으므로 목록을 넘어 결과를 재사용하지 않는다.
 * 세기는 구독이 아니라 [scope]에서 돌며, 같은 폴더를 여러 구독이 기다려도 한 번만 센다.
 * 디렉터리 읽기는 중간에 끊을 수 없으므로, 읽기를 시작한 세기는 구독이 모두 떠나도(행이 화면을 벗어남) 끝까지 세어 결과를 남긴다.
 * 아직 [permits]를 기다리던 세기는 구독이 모두 떠나면 취소한다 — 빠르게 스크롤해 지나친 폴더까지 세지 않도록.
 * 메인 스레드에서만 쓴다 — 결과 보관은 동기화하지 않는다.
 * @param countChildren 폴더 하나의 바로 아래 항목 수를 세는 함수
 * @param permits 동시에 세는 폴더 수를 제한하는 세마포어. 빠르게 스크롤할 때 디렉터리 읽기가 한꺼번에 몰리지 않도록 목록들이 함께 쓴다
 * @param scope 세기를 실행하는 범위. 메인 스레드에서 실행해야 한다
 */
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
