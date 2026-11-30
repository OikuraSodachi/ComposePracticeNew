package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ConnectionLossNotice
import com.todokanai.composepracticenew.model.PendingNotice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 원격 세션이 끊김을 넣고, 화면이 꺼내 알리는 알림함.
 * 연결 상태를 관찰해 넣지 않고, 연결 상태를 끊김으로 바꾸는 곳(`FtpSessionManager`)이 같은 잠금 안에서 넣는다(#281) — 상태 흐름은 빠르게 이어진 변화를 합쳐 끊김을 건너뛸 수 있으므로.
 * 화면에 알리기 전에 새 연결을 시작하면 뺀다 — 새 연결이 끊긴 것으로 보이지 않도록.
 */
@Singleton
class ConnectionLossNotices @Inject constructor() : ConnectionLossNoticeRepository, ConnectionLossNoticeReporter {

    /** 끊김을 보관하고 꺼내 주는 알림함. 끊김은 연결마다 한 번이라 연결 시도 수를 넘지 않는다. */
    private val box = NoticeBox<ConnectionLossNotice>()

    override val pending: StateFlow<List<PendingNotice<ConnectionLossNotice>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    override fun report() = box.report(ConnectionLossNotice)

    override fun connectionStarted() = box.discard { true }

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) = box.complete(id)

    override fun release(id: Long) = box.release(id)
}
