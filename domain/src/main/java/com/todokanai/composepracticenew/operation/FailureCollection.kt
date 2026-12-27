package com.todokanai.composepracticenew.operation

import com.todokanai.composepracticenew.model.FailedItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.failedItemsAt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * [items]의 각 항목에 [action]을 수행한다. 한 항목이 실패해도 나머지를 끝까지 진행하고, 실패한 항목이 있으면 모아 [IoResult.PartiallyFailed]로 한 번에 돌려준다.
 * 연결 끊김([IoResult.ConnectionLost])은 모으지 않고 남은 항목을 시도하지 않은 채 즉시 돌려준다.
 * 항목 작업이 [IoResult.PartiallyFailed]를 돌려주면 감싸지 않고, 그 실패 목록을 이 항목 이름 아래 경로로 옮겨 합친다.
 * 항목을 시도하기 전마다 취소를 확인한다. 마지막 항목을 마친 뒤에는 확인하지 않아 그때의 취소가 결과를 버리지 않는다.
 * 취소와 구현 오류(예외)는 잡지 않고 그대로 전파한다.
 * @param nameOf 실패 경로로 쓸 항목 이름. 바깥 작업 기준 상대 경로이며, 빈 문자열이면 작업 대상 자신이다
 */
suspend fun <T> forEachCollectingFailures(
    items: Collection<T>,
    nameOf: (T) -> String,
    action: suspend (T) -> IoResult<Unit>
): IoResult<Unit> = forEachCollectingFailures(items, nameOf, isBlockedBy = { _, _ -> false }, onBlocked = {}, action)

/**
 * 앞선 실패가 뒤 항목을 막을 수 있는 작업의 [forEachCollectingFailures].
 * [isBlockedBy]가 true인 항목(앞선 실패 때문에 성공할 수 없는 항목)은 시도하지도, 실패로 세지도 않고 [onBlocked]로 알린다.
 * @param isBlockedBy (항목, 앞서 실패한 항목)을 받는다
 */
suspend fun <T> forEachCollectingFailures(
    items: Collection<T>,
    nameOf: (T) -> String,
    isBlockedBy: (item: T, failed: T) -> Boolean,
    onBlocked: (T) -> Unit,
    action: suspend (T) -> IoResult<Unit>
): IoResult<Unit> {
    val failedItems = mutableListOf<T>()
    val failures = mutableListOf<FailedItem>()
    for (item in items) {
        if (failedItems.any { failed -> isBlockedBy(item, failed) }) {
            onBlocked(item)
            continue
        }
        currentCoroutineContext().ensureActive()
        when (val result = action(item)) {
            is IoResult.Success -> Unit
            is IoResult.ConnectionLost -> return result
            is IoResult.ItemFailed, is IoResult.PartiallyFailed -> {
                failedItems += item
                failures += result.failedItemsAt(nameOf(item))
            }
        }
    }
    return if (failures.isEmpty()) IoResult.Done else IoResult.PartiallyFailed(failures)
}
