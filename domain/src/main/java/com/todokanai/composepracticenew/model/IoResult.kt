package com.todokanai.composepracticenew.model

/** 이 결과를 돌려주는 함수는 취소와 구현 오류에만 예외를 던진다. */
sealed interface IoResult<out T> {

    data class Success<out T>(val value: T) : IoResult<T>

    sealed interface Failure : IoResult<Nothing>

    /** 대상 하나가 실패했다. 저장소·세션은 계속 쓸 수 있으므로, 여러 대상을 처리하는 작업은 이 대상만 실패로 모으고 다음 대상을 진행한다. */
    data class ItemFailed(val reason: FailureReason?) : Failure

    /** 여러 하위 항목 중 일부가 실패했다. [failures]는 비어 있지 않아야 한다. */
    data class PartiallyFailed(val failures: List<FailedItem>) : Failure {
        init {
            require(failures.isNotEmpty()) { "실패한 항목이 없는 부분 실패는 만들 수 없다" }
        }
    }

    /**
     * 원격 연결이 없거나 작업 도중 끊겨 남은 원격 작업을 진행할 수 없다.
     * 여러 대상을 처리하는 작업은 이 결과를 받으면 나머지 대상을 시도하지 않고 즉시 중단한다.
     */
    data class ConnectionLost(val reason: FailureReason) : Failure

    companion object {
        val Done: IoResult<Unit> = Success(Unit)
    }
}

inline fun <T, R> IoResult<T>.andThen(next: (T) -> IoResult<R>): IoResult<R> = when (this) {
    is IoResult.Success -> next(value)
    is IoResult.Failure -> this
}

inline fun <T, R> IoResult<T>.map(transform: (T) -> R): IoResult<R> = when (this) {
    is IoResult.Success -> IoResult.Success(transform(value))
    is IoResult.Failure -> this
}

/**
 * 부분 실패는 항목마다 [path] 아래 경로로 옮기고, 그 밖의 실패는 [path]의 실패 하나가 된다.
 * @param path 이 실패를 낸 항목의 경로. 빈 문자열이면 작업 대상 자신이다
 */
fun IoResult.Failure.failedItemsAt(path: String): List<FailedItem> = when (this) {
    is IoResult.ItemFailed -> listOf(FailedItem(path, reason))
    is IoResult.ConnectionLost -> listOf(FailedItem(path, reason))
    is IoResult.PartiallyFailed -> failures.map { it.under(path) }
}

inline fun <T> IoResult<T>.valueOr(onFailure: (IoResult.Failure) -> Nothing): T = when (this) {
    is IoResult.Success -> value
    is IoResult.Failure -> onFailure(this)
}

inline fun <T> IoResult<T>.onSuccess(action: (T) -> Unit): IoResult<T> = also { if (it is IoResult.Success) action(it.value) }
