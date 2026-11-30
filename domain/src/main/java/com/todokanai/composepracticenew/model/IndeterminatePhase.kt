package com.todokanai.composepracticenew.model

/**
 * 퍼센트 없이 움직이는 막대로 보이는 진행 단계([ProgressPhase]의 한 갈래). 끝나야 전체를 알 수 있거나 진행량을 셀 수 없는 단계다.
 * 보고하는 이유와 받는 쪽의 처리는 `.claude/rules/progress-notices.md`에 있다.
 */
sealed interface IndeterminatePhase : ProgressPhase {

    /**
     * 처리를 시작하기 전에 대상 트리를 훑는 준비 단계(전체 크기·항목 수 산정, 원격 트리 수집).
     * 훑기가 끝나야 전체를 알 수 있으므로 지금까지 찾은 항목 수만 담는다.
     * @param foundEntries 지금까지 찾은 항목 수
     * @param currentName 마지막으로 찾은 항목의 이름
     */
    data class Preparing(
        val foundEntries: Int,
        val currentName: String
    ) : IndeterminatePhase

    /**
     * 압축 해제 전에 비밀번호를 압축 파일의 내용으로 확인하는 단계.
     * @param archiveName 비밀번호를 확인하는 압축 파일의 표시 이름
     */
    data class CheckingPassword(
        val archiveName: String
    ) : IndeterminatePhase
}
