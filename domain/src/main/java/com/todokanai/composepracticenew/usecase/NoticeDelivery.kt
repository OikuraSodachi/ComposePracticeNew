package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.repository.NoticeInbox
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select

/**
 * 알림함의 알림을 [show]로 하나씩, 앞 알림을 다 보여 준 뒤에 다음 알림을 꺼내 넘긴다. 취소될 때까지 돌아오지 않으며, 화면이 보이는 동안만 부른다 —
 * 보이는 화면이 없는 동안 생긴 알림과 보여 주는 도중 화면이 사라진 알림은 다시 보일 때 넘긴다.
 * 알림마다 먼저 꺼낸 한 곳에만 넘기므로 여러 화면이 함께 불러도 한 번만 알린다.
 * 한 번에 하나만 꺼내므로 꺼냈는데 보여 주지 못하고 쌓이는 알림이 없다 — 표시 수단의 한도를 넘어 버려지는 일이 없도록.
 * 보여 주는 도중 취소되면 그 알림을 돌려놓아 다음에 다시 알린다. 보여 주는 도중 알림함에서 빠진 알림(더는 사실이 아님)은 [show]를 취소해 멈춘다.
 * @param show 알림을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수. 취소되면 보여 주던 것을 거둬야 한다
 * @return 돌아오지 않는다(취소로만 끝난다)
 */
internal suspend fun <T> NoticeInbox<T>.deliverOneByOne(show: suspend (T) -> Unit): Nothing =
    pending.collect { notices ->
        notices.forEach { if (claim(it.id)) showClaimed(it, show) }
    }

/**
 * 꺼낸 [notice]를 [show]로 보여 주고, 다 보여 줬으면 지우고 아니면 돌려놓는다.
 * @param notice 이 수집이 꺼낸 알림
 * @param show 알림을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
 * @return Unit
 */
private suspend fun <T> NoticeInbox<T>.showClaimed(notice: PendingNotice<T>, show: suspend (T) -> Unit) {
    var shown = false
    try {
        shown = showUnlessWithdrawn(notice, show)
    } finally {
        if (shown) complete(notice.id) else release(notice.id)
    }
}

/**
 * 꺼낸 [notice]를 [show]로 보여 주되, 그동안 알림함에서 빠지면 [show]를 취소한다.
 * @param notice 이 수집이 꺼낸 알림
 * @param show 알림을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수
 * @return 다 보여 줬으면 true, 빠져서 멈췄으면 false
 */
private suspend fun <T> NoticeInbox<T>.showUnlessWithdrawn(notice: PendingNotice<T>, show: suspend (T) -> Unit): Boolean =
    coroutineScope {
        val showing = async { show(notice.content) }
        val withdrawn = async { claimedIds.first { notice.id !in it } }
        select {
            showing.onAwait { true }
            withdrawn.onAwait { false }
        }.also { coroutineContext.cancelChildren() }
    }
