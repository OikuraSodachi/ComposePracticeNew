package com.todokanai.composepracticenew.datasource

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.AccessDeniedException

@RunWith(AndroidJUnit4::class)
class ZipFileOpeningDeviceTest {

    private val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "zip-opening-test").apply { mkdirs() }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun 읽을_권한이_없는_파일은_손상이_아니라_접근_거부로_실패한다() {
        val zip = Zip4j2116AesZip.writeTo(File(dir, "a.zip"))
        assertTrue(zip.setReadable(false))

        assertThrows(AccessDeniedException::class.java) { openZipFile(zip) }
    }
}
