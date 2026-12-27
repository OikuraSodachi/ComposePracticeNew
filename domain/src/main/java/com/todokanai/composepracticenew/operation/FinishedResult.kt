package com.todokanai.composepracticenew.operation

import kotlinx.coroutines.CancellationException

/**
 * [run]이 일의 결과를 이미 냈으면 그 뒤에 온 취소보다 결과를 앞세워 돌려준다. 결과가 나오기 전의 취소는 그대로 전파한다.
 * @param run 일을 마친 자리에서 결과를 받은 함수(finish)에 넘긴다
 */
suspend fun <T> keepingFinished(run: suspend (finish: (T) -> T) -> T): T {
    var finished: Finished<T>? = null
    return try {
        run { result -> result.also { finished = Finished(it) } }
    } catch (e: CancellationException) {
        (finished ?: throw e).result
    }
}

private class Finished<T>(val result: T)
