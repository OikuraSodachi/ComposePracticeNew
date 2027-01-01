package com.todokanai.composepracticenew.data.notice

import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.repository.NoticeInbox
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

class NoticeBox<T> : NoticeInbox<T> {

    private val lock = Any()

    private var nextId = 0L

    private val _pending = MutableStateFlow<List<PendingNotice<T>>>(emptyList())

    private val claimed = MutableStateFlow<Map<Long, PendingNotice<T>>>(emptyMap())

    override val pending: StateFlow<List<PendingNotice<T>>> = _pending.asStateFlow()

    override val claimedIds: Flow<Set<Long>> = claimed.map { it.keys }

    fun report(content: T) {
        synchronized(lock) { _pending.value += PendingNotice(nextId++, content) }
    }

    fun discard(obsolete: (T) -> Boolean) {
        synchronized(lock) {
            _pending.value = _pending.value.filterNot { obsolete(it.content) }
            claimed.value = claimed.value.filterValues { !obsolete(it.content) }
        }
    }

    fun isEmpty(): Boolean = synchronized(lock) { _pending.value.isEmpty() && claimed.value.isEmpty() }

    override fun claim(id: Long): Boolean = synchronized(lock) {
        val notice = _pending.value.find { it.id == id } ?: return false
        _pending.value -= notice
        claimed.value += id to notice
        true
    }

    override fun complete(id: Long) {
        synchronized(lock) { claimed.value -= id }
    }

    override fun release(id: Long) {
        synchronized(lock) {
            val notice = claimed.value[id] ?: return
            claimed.value -= id
            _pending.value = (_pending.value + notice).sortedBy { it.id }
        }
    }
}
