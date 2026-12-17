package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.PreferenceFailure

/** 설정 저장 함수는 결과를 돌려주지 않으므로 실패는 이 알림으로만 드러난다. */
interface PreferenceFailureRepository : NoticeInbox<PreferenceFailure>
