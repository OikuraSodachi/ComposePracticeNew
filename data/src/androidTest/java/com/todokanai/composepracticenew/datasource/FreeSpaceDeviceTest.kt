package com.todokanai.composepracticenew.datasource

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.NoSuchFileException

@RunWith(AndroidJUnit4::class)
class FreeSpaceDeviceTest {

    private val dir = InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)!!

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
}
