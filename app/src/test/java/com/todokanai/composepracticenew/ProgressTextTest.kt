package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.ui.model.IndeterminatePhaseModel
import com.todokanai.composepracticenew.ui.model.KnownSizeProgressModel
import com.todokanai.composepracticenew.ui.model.UiText
import com.todokanai.composepracticenew.ui.model.knownPartTextOf
import com.todokanai.composepracticenew.ui.model.phaseTextOf
import com.todokanai.composepracticenew.ui.model.remainingTimeTextOf
import com.todokanai.composepracticenew.ui.model.unknownFilesTextOf
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ProgressTextTest {

    private val knownSize = KnownSizeProgressModel(
        progress = 40,
        writtenSize = "4 KB",
        totalSize = "10 KB",
        unknownFileCount = 2,
        unknownWrittenSize = "3 KB"
    )

    @Test
    fun `남은 시간은 1분 전까지 5초 단위로, 그 뒤로는 분 단위로 올린다`() {
        val expected: Map<Duration, UiText> = mapOf(
            1.milliseconds to UiText.Resource(R.string.progress_remaining_seconds, listOf(5)),
            21.seconds to UiText.Resource(R.string.progress_remaining_seconds, listOf(25)),
            55.seconds to UiText.Resource(R.string.progress_remaining_seconds, listOf(55)),
            56.seconds to UiText.Resource(R.string.progress_remaining_minutes, listOf(1)),
            61.seconds to UiText.Resource(R.string.progress_remaining_minutes, listOf(2)),
            59.minutes + 1.seconds to UiText.Resource(R.string.progress_remaining_hours, listOf(1)),
            80.minutes to UiText.Resource(R.string.progress_remaining_hours_minutes, listOf(1, 20)),
            24.hours - 1.minutes to UiText.Resource(R.string.progress_remaining_hours_minutes, listOf(23, 59)),
            24.hours to UiText.Resource(R.string.progress_remaining_over_a_day),
            1_000_000_000.days to UiText.Resource(R.string.progress_remaining_over_a_day)
        )

        assertEquals(expected, expected.mapValues { (remaining, _) -> remainingTimeTextOf(remaining) })
    }

    @Test
    fun `준비 단계는 찾은 항목 수를 넣은 준비 문구다`() {
        assertEquals(
            UiText.Resource(R.string.progress_preparing, listOf(7)),
            phaseTextOf(IndeterminatePhaseModel.Preparing(foundEntries = 7, currentName = "a.txt"))
        )
    }

    @Test
    fun `비밀번호 확인 단계는 인자 없는 확인 문구다`() {
        assertEquals(
            UiText.Resource(R.string.progress_checking_password),
            phaseTextOf(IndeterminatePhaseModel.CheckingPassword(archiveName = "a.zip"))
        )
    }

    @Test
    fun `아는 부분 문구는 퍼센트를 넣는다`() {
        assertEquals(UiText.Resource(R.string.progress_known_part, listOf(40)), knownPartTextOf(40))
    }

    @Test
    fun `모르는 파일 문구는 작업 종류로 리소스를 고르고 파일 수와 처리한 크기를 넣는다`() {
        val expected: Map<FileOperationType, Int> = mapOf(
            FileOperationType.DOWNLOAD to R.string.progress_unknown_files_received,
            FileOperationType.UPLOAD to R.string.progress_unknown_files_sent,
            FileOperationType.COPY to R.string.progress_unknown_files_processed,
            FileOperationType.MOVE to R.string.progress_unknown_files_processed,
            FileOperationType.DELETE to R.string.progress_unknown_files_processed,
            FileOperationType.REMOTE_DELETE to R.string.progress_unknown_files_processed,
            FileOperationType.COMPRESS to R.string.progress_unknown_files_processed,
            FileOperationType.UNZIP to R.string.progress_unknown_files_processed,
            FileOperationType.ARCHIVE_COPY to R.string.progress_unknown_files_processed,
            FileOperationType.ARCHIVE_ADD to R.string.progress_unknown_files_processed,
            FileOperationType.ARCHIVE_RENAME to R.string.progress_unknown_files_processed,
            FileOperationType.ARCHIVE_DELETE to R.string.progress_unknown_files_processed,
            FileOperationType.ARCHIVE_MOVE to R.string.progress_unknown_files_processed
        )
        assertEquals(FileOperationType.entries.toSet(), expected.keys)
        expected.forEach { (type, res) ->
            assertEquals("$type", UiText.Resource(res, listOf(2, "3 KB")), unknownFilesTextOf(knownSize, type))
        }
    }
}
