package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ProgressState
import kotlinx.coroutines.flow.StateFlow

interface ProgressRepository {
    /** 진행 중인 모든 작업의 진행 상태. 키는 작업 인스턴스 ID다. */
    val progressMap: StateFlow<Map<Int, ProgressState>>
}
