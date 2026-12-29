package com.todokanai.composepracticenew.datasource

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class LocalDiskSyncDeviceTest {

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val internalDir = File(context.filesDir, "disk-sync-test").apply { mkdirs() }
    private val externalDir = File(context.getExternalFilesDir(null)!!, "disk-sync-test").apply { mkdirs() }

    @After
    fun tearDown() {
        internalDir.deleteRecursively()
        externalDir.deleteRecursively()
    }

    @Test
    fun 내부_저장소의_폴더를_기록할_수_있다() {
        File(internalDir, "a.txt").writeText("A")

        forceToDisk(internalDir)

        assertEquals(listOf("a.txt"), internalDir.list()!!.toList())
    }

    @Test
    fun 외부_저장소의_폴더를_기록할_수_있다() {
        File(externalDir, "a.txt").writeText("A")

        forceToDisk(externalDir)

        assertEquals(listOf("a.txt"), externalDir.list()!!.toList())
    }

    @Test
    fun 실제_기록을_쓰는_교차_파티션_이동이_원본을_옮긴다() {
        val source = File(internalDir, "src").apply { mkdirs(); File(this, "sub").mkdirs(); File(this, "sub/a.txt").writeText("A") }
        val transfer = LocalTreeTransfer(isSamePartition = { _, _ -> false }, freeSpaceOf = File::getFreeSpace, syncToDisk = ::forceToDisk, leftovers = UnexpectedLeftoverDiscarder, ioDispatcher = Dispatchers.IO)

        val result = runBlocking { transfer.move(setOf(source.path), externalDir.path, { error("겹침 없음: $it") }) {} }

        assertEquals(IoResult.Done, result)
        assertEquals("A", File(externalDir, "src/sub/a.txt").readText())
        assertFalse(source.exists())
    }
}
