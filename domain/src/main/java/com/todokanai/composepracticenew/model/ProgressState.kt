package com.todokanai.composepracticenew.model

import kotlin.time.Duration

/** @param remaining 끝날 때까지 남은 시간의 추정. 추정할 수 없으면 null */
data class ProgressState(
    val operationType: FileOperationType,
    val phase: ProgressPhase,
    val remaining: Duration? = null
)

sealed interface ProgressPhase {

    data object Starting : ProgressPhase

    /** @param passedOver [processed] 중 시도하지 않고 넘어간 항목 수(읽지 못한 항목, 앞선 실패에 막힌 항목 등) */
    data class Counted(
        val processed: Int,
        val passedOver: Int,
        val total: Int,
        val currentName: String
    ) : ProgressPhase {
        init {
            require(total >= 1 && processed in 0..total && passedOver in 0..processed) {
                "Counted 계약 위반: processed=$processed, passedOver=$passedOver, total=$total"
            }
        }

        val percent: Int get() = processed * 100 / total
    }

    /**
     * @param amount 작업 전체에 대한 바이트 진행
     * @param passedOverBytes [writtenBytes] 중 실제로 옮기지 않고 넘어간 바이트(건너뛴 파일, 이름만 바꿔 옮긴 파일 등)
     * @param fileIndex 지금 처리하는 파일의 1-based 순번. 시작 전이면 0, 끝났으면 [fileCount]
     * @param currentFile 지금 처리하는 파일. 시작·완료 보고처럼 처리 중인 파일이 없으면 null
     */
    data class Bytes(
        val amount: ByteAmount,
        val writtenBytes: Long,
        val passedOverBytes: Long,
        val fileIndex: Int,
        val fileCount: Int,
        val currentFile: CurrentFile?
    ) : ProgressPhase
}

sealed interface ByteAmount {

    /**
     * 모든 파일의 크기를 알아 퍼센트를 낼 수 있는 진행.
     * @param percent 0~100. 100은 작업 전체가 끝났다는 뜻이다
     */
    data class Known(
        val percent: Int,
        val totalBytes: Long
    ) : ByteAmount

    /** 크기를 모르는 파일이 섞여 퍼센트를 낼 수 없는 진행. */
    data class PartlyUnknown(
        val knownSize: KnownSizeProgress
    ) : ByteAmount
}

data class CurrentFile(
    val name: String,
    val bytes: Long?
)
