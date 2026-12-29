package com.todokanai.composepracticenew.datasource

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.coroutines.CoroutineContext

class LocalFileDataSourceDirectoryAccessTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val dispatcher = CountingDispatcher()

    private val dataSource = LocalFileDataSource(dispatcher)

    @Test
    fun `빈 폴더와 항목이 있는 폴더는 열 수 있다`() = runBlocking {
        val empty = temp.newFolder("empty")
        val filled = temp.newFolder("filled").apply { resolve("a.txt").writeText("a") }

        assertTrue(dataSource.canOpenDirectory(empty.absolutePath))
        assertTrue(dataSource.canOpenDirectory(filled.absolutePath))
    }

    @Test
    fun `없는 경로와 파일은 열 수 없다`() = runBlocking {
        assertFalse(dataSource.canOpenDirectory(temp.root.resolve("missing").absolutePath))
        assertFalse(dataSource.canOpenDirectory(temp.newFile("f.txt").absolutePath))
    }

    @Test
    fun `읽을 수 없는 폴더는 열 수 없다`() {
        val locked = temp.newFolder("locked")
        assumeUnlistable(locked)
        try {
            assertFalse(runBlocking { dataSource.canOpenDirectory(locked.absolutePath) })
        } finally {
            restoreListable(locked)
        }
    }

    @Test
    fun `폴더 확인과 목록 조회는 부른 스레드가 아니라 주입한 디스패처에서 한다`() = runBlocking {
        dataSource.canOpenDirectory(temp.root.absolutePath)
        assertEquals(1, dispatcher.dispatched)

        dataSource.listFiles(temp.root.absolutePath)
        assertEquals(2, dispatcher.dispatched)
    }

    private class CountingDispatcher : CoroutineDispatcher() {
        @Volatile var dispatched = 0
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatched++
            Dispatchers.IO.dispatch(context, block)
        }
    }
}
