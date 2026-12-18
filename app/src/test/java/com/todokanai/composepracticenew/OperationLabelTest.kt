package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.ui.model.operationLabelRes
import org.junit.Assert.assertEquals
import org.junit.Test

class OperationLabelTest {

    private val expected: Map<FileOperationType?, Int> = mapOf(
        FileOperationType.COPY to R.string.progress_copying,
        FileOperationType.MOVE to R.string.progress_moving,
        FileOperationType.DELETE to R.string.progress_deleting,
        FileOperationType.REMOTE_DELETE to R.string.progress_deleting,
        FileOperationType.COMPRESS to R.string.progress_compressing,
        FileOperationType.UNZIP to R.string.progress_unzipping,
        FileOperationType.ARCHIVE_COPY to R.string.progress_copying,
        FileOperationType.ARCHIVE_ADD to R.string.progress_adding_to_archive,
        FileOperationType.ARCHIVE_RENAME to R.string.progress_renaming_in_archive,
        FileOperationType.ARCHIVE_DELETE to R.string.progress_deleting_in_archive,
        FileOperationType.ARCHIVE_MOVE to R.string.progress_moving_in_archive,
        FileOperationType.DOWNLOAD to R.string.progress_downloading,
        FileOperationType.UPLOAD to R.string.progress_uploading,
        null to R.string.progress_processing
    )

    @Test
    fun `작업 종류마다 그 작업의 문구를 고른다`() {
        expected.forEach { (type, res) ->
            assertEquals("$type", res, operationLabelRes(type))
        }
    }

    @Test
    fun `모든 작업 종류의 기대 문구를 확인한다`() {
        assertEquals(FileOperationType.entries.toSet<FileOperationType?>() + null, expected.keys)
    }
}
