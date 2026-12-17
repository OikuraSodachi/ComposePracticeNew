package com.todokanai.composepracticenew.model

/** 끝나야 전체를 알 수 있거나 진행량을 셀 수 없는 단계. */
sealed interface IndeterminatePhase : ProgressPhase {

    data class Preparing(
        val foundEntries: Int,
        val currentName: String
    ) : IndeterminatePhase

    data class CheckingPassword(
        val archiveName: String
    ) : IndeterminatePhase
}
