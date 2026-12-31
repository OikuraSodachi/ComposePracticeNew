package com.todokanai.composepracticenew.datasource

import android.system.Os
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.AccessDeniedException
import java.nio.file.FileSystemException
import java.nio.file.NoSuchFileException

@RunWith(AndroidJUnit4::class)
class FreeSpaceDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = context.getExternalFilesDir(null)!!
    private val internalDir = File(context.filesDir, "free-space-test").apply { mkdirs() }

    @After
    fun tearDown() {
        internalDir.deleteRecursively()
    }

    @Test
    fun 있는_폴더의_여유_공간을_알린다() {
        assertTrue(LocalFileChecks.freeSpaceOf(dir) > 0)
    }

    @Test
    fun 없는_폴더는_0이_아니라_없는_경로로_실패한다() {
        val missing = File(dir, "missing-776")

        val thrown = assertThrows(NoSuchFileException::class.java) { LocalFileChecks.freeSpaceOf(missing) }

        assertEquals(missing.path, thrown.file)
    }

    @Test
    fun 들어갈_수_없는_폴더_안은_권한_없음으로_실패한다() {
        val locked = File(internalDir, "locked").apply { mkdirs() }
        val inside = File(locked, "inside").apply { mkdirs() }
        Os.chmod(locked.path, 0)

        val thrown = try {
            assertThrows(AccessDeniedException::class.java) { LocalFileChecks.freeSpaceOf(inside) }
        } finally {
            Os.chmod(locked.path, OsConstants.S_IRWXU)
        }

        assertEquals(inside.path, thrown.file)
    }

    @Test
    fun 그_밖의_실패는_시스템이_알린_이유를_담는다() {
        val belowFile = File(File(internalDir, "file").apply { writeText("x") }, "child")

        val thrown = assertThrows(FileSystemException::class.java) { LocalFileChecks.freeSpaceOf(belowFile) }

        assertEquals(belowFile.path, thrown.file)
        assertEquals(Os.strerror(OsConstants.ENOTDIR), thrown.reason)
    }
}
