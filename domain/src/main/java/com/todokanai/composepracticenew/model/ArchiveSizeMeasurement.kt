package com.todokanai.composepracticenew.model

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

sealed interface ArchiveSizeMeasurement {

    data class Complete(val bytes: Long) : ArchiveSizeMeasurement

    /** 압축 파일에 크기가 적히지 않은 항목이 있어, 적힌 크기만 더한 하한이다. [unrecordedCount]는 1 이상이어야 한다. */
    data class LowerBound(val bytes: Long, val unrecordedCount: Int) : ArchiveSizeMeasurement {
        init {
            require(unrecordedCount > 0) { "크기가 적히지 않은 항목이 없는 하한은 만들 수 없다" }
        }
    }

    /** 적힌 크기의 합이 Long 범위를 넘는다. 크기가 적히지 않은 항목이 함께 있어도 이 결과다. */
    data object Overflow : ArchiveSizeMeasurement
}

/** [entries]와 그 폴더 아래 모든 항목(링크·압축 해제 위치 밖 경로 항목 포함)의 크기를 더한다. 부르는 쪽의 디스패처에서 계산하고, 취소되면 멈춘다. */
suspend fun measureArchiveSize(entries: List<ArchiveEntry>): ArchiveSizeMeasurement {
    var bytes = 0L
    var unrecorded = 0
    val pending = ArrayDeque(entries)
    while (pending.isNotEmpty()) {
        currentCoroutineContext().ensureActive()
        when (val entry = pending.removeLast()) {
            is ArchiveEntry.Folder -> pending.addAll(entry.contents.entries)
            is ArchiveEntry.File, is ArchiveEntry.Link, is ArchiveEntry.UnsafePath -> {
                val size = entry.sizeBytes
                when {
                    size == null -> unrecorded++
                    size > Long.MAX_VALUE - bytes -> return ArchiveSizeMeasurement.Overflow
                    else -> bytes += size
                }
            }
        }
    }
    return if (unrecorded == 0) ArchiveSizeMeasurement.Complete(bytes) else ArchiveSizeMeasurement.LowerBound(bytes, unrecorded)
}
