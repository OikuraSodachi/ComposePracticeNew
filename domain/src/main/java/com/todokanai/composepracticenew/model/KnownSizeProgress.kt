package com.todokanai.composepracticenew.model

/**
 * 크기를 아는 부분은 [knownCompletedBytes]가 [knownTotalBytes]에 닿았을 때만 끝난 것이다 — [knownWrittenBytes]가 합에 닿아도 받는 쪽이 처리를 마쳤다고 확인하기 전이면 끝나지 않았다.
 * @param knownWrittenBytes 크기를 아는 파일들의 진행 바이트. [knownCompletedBytes]와 받는 중인 파일의 몫(알려진 크기까지)의 합이며, 받다가 실패한 파일은 들어가지 않는다
 * @param knownCompletedBytes 크기를 아는 파일 중 처리 완료되었거나 옮기지 않고 넘어간 파일들의 알려진 크기 합
 * @param unknownFileCount 크기를 모르는 파일 수(1 이상)
 */
data class KnownSizeProgress(
    val knownTotalBytes: Long,
    val knownWrittenBytes: Long,
    val knownCompletedBytes: Long,
    val unknownFileCount: Int,
    val unknownWrittenBytes: Long
)
