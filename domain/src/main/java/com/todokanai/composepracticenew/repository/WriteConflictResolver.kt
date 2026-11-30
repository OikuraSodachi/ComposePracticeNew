package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflict

/**
 * 쓰기 중에 같은 이름의 항목을 만난 파일 작업 구현이 처리 방법을 묻는 통로.
 * 로컬에 쓰는 작업(복사·이동·압축 해제·다운로드)의 이름 충돌은 목록이 아니라 쓰는 시점의 파일 시스템 결과로 판정한다(#316).
 * 구현은 덮어쓰지 않는 쓰기를 먼저 시도하고, 파일 시스템이 이미 있다고 알릴 때만 묻는다 — 확인과 쓰기 사이에 생긴 항목도 묻지 않고 덮어쓰지 않도록.
 * 같은 항목인지도 파일 시스템이 정하므로, 함께 보내는 항목끼리의 겹침도 같은 길로 묻는다.
 * 처리: 파일은 덮어쓰기, 폴더끼리는 합치기(안쪽 항목을 다시 하나씩 판정), 파일·폴더가 엇갈리면 건너뛰기만 고를 수 있다. 압축 해제는 폴더를 묻지 않고 합친다.
 * 건너뛰기는 기존 항목을 그대로 두며, 폴더면 원본 폴더 안쪽 전체를 건너뛴다. 이동에서 건너뛴 항목은 원래 자리에 남는다.
 * "나머지에도 적용"은 겹침 종류별로, 그 작업 안에서만 쓴다. 그래서 한 번의 확인으로 고른 항목들은 작업 하나로 실행한다(다운로드 포함) —
 * 질문의 취소·진행 다이얼로그의 취소·"나머지에도 적용"이 모두 같은 범위에 걸리도록.
 * 답을 기다리는 동안 작업이 멈춘다. 사용자가 작업을 취소했거나 답이 오지 않으면 CancellationException을 던지며, 구현은 그것을 잡지 않고 전파한다.
 */
fun interface WriteConflictResolver {
    /**
     * [conflict]를 어떻게 처리할지 정한다.
     * @param conflict 겹친 항목
     * @return 처리 방법. [com.todokanai.composepracticenew.model.WriteConflictKind.canProceed]가 아닌 겹침에는 SKIP만 돌려준다
     */
    suspend fun resolve(conflict: WriteConflict): ConflictChoice
}
