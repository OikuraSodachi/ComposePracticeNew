package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.FailureReason
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

        assertEquals(IoResult.Done, dataSource.checkListable(empty.absolutePath))
        assertEquals(IoResult.Done, dataSource.checkListable(filled.absolutePath))
    }

    @Test
    fun `없는 경로와 파일은 열 수 없는 이유를 알린다`() = runBlocking {
        assertEquals(notListed(ListingRefusal.NOT_FOUND), dataSource.checkListable(temp.root.resolve("missing").absolutePath))
        assertEquals(notListed(ListingRefusal.NOT_FOLDER), dataSource.checkListable(temp.newFile("f.txt").absolutePath))
    }

    @Test
    fun `읽을 수 없는 폴더는 권한 없음을 알린다`() {
        val locked = temp.newFolder("locked")
        assumeUnlistable(locked)
        try {
            assertEquals(notListed(ListingRefusal.ACCESS_DENIED), runBlocking { dataSource.checkListable(locked.absolutePath) })
        } finally {
            restoreListable(locked)
        }
    }

    @Test
    fun `폴더 확인과 목록 조회는 부른 스레드가 아니라 주입한 디스패처에서 한다`() = runBlocking {
        dataSource.checkListable(temp.root.absolutePath)
        assertEquals(1, dispatcher.dispatched)

        dataSource.listFiles(temp.root.absolutePath)
        assertEquals(2, dispatcher.dispatched)
    }

    private fun notListed(kind: ListingRefusal) = IoResult.ItemFailed(FailureReason.FolderNotListed(kind))

    private class CountingDispatcher : CoroutineDispatcher() {
        @Volatile var dispatched = 0
            private set

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            dispatched++
            Dispatchers.IO.dispatch(context, block)
        }
    }
}
