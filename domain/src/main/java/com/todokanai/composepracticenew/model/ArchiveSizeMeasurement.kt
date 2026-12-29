package com.todokanai.composepracticenew.model

import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive

sealed interface ArchiveSizeMeasurement {

    data class Complete(val bytes: Long) : ArchiveSizeMeasurement

    data class LowerBound(val bytes: Long, val unrecordedCount: Int) : ArchiveSizeMeasurement {
        init {
            require(unrecordedCount > 0) { "크기가 적히지 않은 항목이 없는 하한은 만들 수 없다" }
        }
    }

    /** 적힌 크기의 합이 Long 범위를 넘는다. 크기가 적히지 않은 항목이 함께 있어도 이 결과다. */
    data object Overflow : ArchiveSizeMeasurement
}

/** [entries]와 그 폴더 아래 모든 항목(링크·압축 해제 위치 밖 경로 항목 포함)의 크기를 더한다. 부른 스레드에서 끝까지 계산하고, [job]이 취소되면 CancellationException으로 멈춘다. */
fun measureArchiveSize(entries: List<ArchiveEntry>, job: Job): ArchiveSizeMeasurement {
    var bytes = 0L
    var unrecorded = 0
    val pending = ArrayDeque(entries)
    while (pending.isNotEmpty()) {
        job.ensureActive()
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
