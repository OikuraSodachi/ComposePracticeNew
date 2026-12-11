package com.todokanai.composepracticenew.model

/**
 * 끝나야 전체를 알 수 있거나 진행량을 셀 수 없는 단계다 — 그동안에도 작업이 멈추지 않았음을 보이도록 보고한다.
 */
sealed interface IndeterminatePhase : ProgressPhase {

    /**
     * 훑기가 끝나야 전체를 알 수 있으므로 지금까지 찾은 항목 수만 담는다.
     */
    data class Preparing(
        val foundEntries: Int,
        val currentName: String
    ) : IndeterminatePhase

    /**
     * 확인할 항목에 닿기까지 앞 항목을 모두 풀어야 하는 형식(solid RAR)이 있어 오래 걸릴 수 있다.
     */
    data class CheckingPassword(
        val archiveName: String
    ) : IndeterminatePhase
}
