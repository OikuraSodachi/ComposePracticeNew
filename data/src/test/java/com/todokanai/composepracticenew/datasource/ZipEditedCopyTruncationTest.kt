package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.ProgressPhase
import net.lingala.zip4j.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.random.Random

class ZipEditedCopyTruncationTest {

    @get:Rule val temp = TemporaryFolder()

    @Test
    fun `사본을 쓰는 동안 원본이 잘리면 압축 파일이 바뀌었다고 알린다`() {
        val zip = temp.root.resolve("a.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            listOf("keep.bin", "drop.bin").forEach { name ->
                out.putNextEntry(ZipEntry(name))
                out.write(Random(0).nextBytes(ENTRY_BYTES))
            }
        }
        val infos = ZipFile(zip).use { zf -> zipHeadersOf(zf).map(::zipEntryInfoOf) }
        val changed = FailureReason.ArchiveChangedWhileReading("a.zip")
        val tracker = ByteProgressTracker(zip.length(), totalFileCount = 1, onProgress = { phase -> if ((phase as ProgressPhase.Bytes).writtenBytes > 0) truncate(zip) })

        val thrown = assertThrows(LocalFailureException::class.java) {
            writeEditedZip(zip, temp.root.resolve("copy.zip"), listingIdOf(infos), ZipEditPlan(listOf(ZipEntryEdit.Keep, ZipEntryEdit.Remove)), changed, tracker)
        }

        assertEquals(changed, thrown.reason)
    }

    private fun truncate(file: File) = RandomAccessFile(file, "rw").use { it.setLength(1) }

    private companion object {
        const val ENTRY_BYTES = 8 * 1024 * 1024
    }
}
