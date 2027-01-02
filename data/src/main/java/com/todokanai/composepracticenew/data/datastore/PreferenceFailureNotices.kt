package com.todokanai.composepracticenew.data.datastore

import android.util.Log
import com.todokanai.composepracticenew.data.notice.NoticeBox
import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.repository.NoticeInbox
import com.todokanai.composepracticenew.repository.PreferenceFailureRepository
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PreferenceFailureNotices private constructor(
    private val box: NoticeBox<PreferenceFailure>,
    private val recordCause: (PreferenceFailure, Throwable) -> Unit
) : PreferenceFailureRepository, NoticeInbox<PreferenceFailure> by box {

    private companion object {
        const val TAG = "PreferenceFailure"
    }

    internal constructor(recordCause: (PreferenceFailure, Throwable) -> Unit) : this(NoticeBox(), recordCause)

    @Inject constructor() : this({ failure, cause -> Log.e(TAG, "설정 저장소 실패: $failure", cause) })

    fun report(failure: PreferenceFailure, cause: Throwable) {
        recordCause(failure, cause)
        box.report(failure)
    }

    fun readRecovered() = box.discard { it == PreferenceFailure.READ }
}
