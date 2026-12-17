package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.repository.NoticeInbox
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.selects.select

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
