package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.PendingNotice
import com.todokanai.composepracticenew.model.PreferenceFailure
import kotlinx.coroutines.flow.StateFlow

/** 앱 설정 저장소의 실패를 알려준다. 설정 저장 함수는 결과를 돌려주지 않으므로 실패는 이 알림으로만 드러난다. */
interface PreferenceFailureRepository : NoticeInbox<PreferenceFailure> {
    /** [PreferenceFailure.READ]는 저장소가 다시 읽히면 버린다 — 더는 기본값으로 보이고 있지 않으므로. */
    override val pending: StateFlow<List<PendingNotice<PreferenceFailure>>>
}
