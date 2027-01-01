package com.todokanai.composepracticenew.data.datastore

import android.util.Log
import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.repository.PreferenceFailureRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferenceFailureNotices internal constructor(
    private val recordCause: (PreferenceFailure, Throwable) -> Unit
) : PreferenceFailureRepository {

    private companion object {
        const val TAG = "PreferenceFailure"
    }

    @Inject constructor() : this({ failure, cause -> Log.e(TAG, "설정 저장소 실패: $failure", cause) })

    private val box = NoticeBox<PreferenceFailure>()

    override val pending: StateFlow<List<PendingNotice<PreferenceFailure>>> get() = box.pending

    override val claimedIds: Flow<Set<Long>> get() = box.claimedIds

    fun report(failure: PreferenceFailure, cause: Throwable) {
        recordCause(failure, cause)
        box.report(failure)
    }

    fun readRecovered() = box.discard { it == PreferenceFailure.READ }

    override fun claim(id: Long): Boolean = box.claim(id)

    override fun complete(id: Long) = box.complete(id)

    override fun release(id: Long) = box.release(id)
}
