package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.repository.NoticeInbox
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select

/** 화면에 알림을 전하는 UseCase. */
interface NoticeDelivery<out T> {
    /**
     * 알리기를 기다리는 알림을 [show]로 하나씩 넘긴다 — 앞 알림을 다 보여 준 뒤에 다음 알림을 꺼낸다. 취소될 때까지 돌아오지 않는다. 화면이 보이는 동안만 부른다.
     * 보여 주는 도중 취소되면 그 알림을 돌려놓아 다음에 다시 알린다. 보여 주는 도중 알림함에서 빠진 알림(더는 사실이 아님)은 [show]를 취소해 멈춘다.
     * @param show 알림을 보여 주고, 다 보여 줄 때까지 돌아오지 않는 함수. 취소되면 보여 주던 것을 거둬야 한다
     */
    suspend fun deliver(show: suspend (T) -> Unit): Nothing
}

internal suspend fun <T> NoticeInbox<T>.deliverOneByOne(show: suspend (T) -> Unit): Nothing =
    pending.collect { notices ->
        notices.forEach { if (claim(it.id)) showClaimed(it, show) }
    }

private suspend fun <T> NoticeInbox<T>.showClaimed(notice: PendingNotice<T>, show: suspend (T) -> Unit) {
    var shown = false
    try {
        shown = showUnlessWithdrawn(notice, show)
    } finally {
        if (shown) complete(notice.id) else release(notice.id)
    }
}

private suspend fun <T> NoticeInbox<T>.showUnlessWithdrawn(notice: PendingNotice<T>, show: suspend (T) -> Unit): Boolean =
    coroutineScope {
        val showing = async { show(notice.content) }
        val withdrawn = async { claimedIds.first { notice.id !in it } }
        select {
            showing.onAwait { true }
            withdrawn.onAwait { false }
        }.also { coroutineContext.cancelChildren() }
    }
