package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflict
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.NoSuchFileException

class LocalConflictWritesTest {

    @get:Rule
    val temp = TemporaryFolder()

    @Test
    fun `부모 폴더가 없으면 묻지 않고 자리를 만들지 못한 실패를 던진다`() {
        val missing = File(temp.root, "missing")
        val noAsk: (WriteConflict) -> ConflictChoice = { fail("물으면 안 된다: $it"); ConflictChoice.SKIP }

        assertThrows(NoSuchFileException::class.java) { createDirectoryResolving(File(missing, "a"), noAsk) }
        assertThrows(NoSuchFileException::class.java) { mergeDirectoryResolving(File(missing, "a"), noAsk) }
        assertThrows(NoSuchFileException::class.java) { openNewFileResolving(File(missing, "a"), noAsk) }
        assertThrows(NoSuchFileException::class.java) { reserveFileResolving(File(missing, "a"), noAsk) }

        assertFalse(missing.exists())
    }
}
