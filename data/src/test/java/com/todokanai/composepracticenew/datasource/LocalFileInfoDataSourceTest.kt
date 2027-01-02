package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ItemAttributes
import com.todokanai.composepracticenew.model.ListingRefusal
import com.todokanai.composepracticenew.model.SizeMeasurement
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException
import java.nio.file.DirectoryIteratorException
import java.nio.file.DirectoryStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime

class LocalFileInfoDataSourceTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val dataSource = LocalFileInfoDataSource(Dispatchers.IO)

    @Test
    fun `중첩 폴더의 파일 크기를 모두 더한다`() = runTest {
        val root = temp.newFolder("root")
        root.resolve("a.bin").writeBytes(ByteArray(10))
        root.resolve("sub/deeper").mkdirs()
        root.resolve("sub/b.bin").writeBytes(ByteArray(20))
        root.resolve("sub/deeper/c.bin").writeBytes(ByteArray(30))

        assertEquals(IoResult.Success(SizeMeasurement.Complete(60)), dataSource.measureSize(listOf(root.absolutePath)))
    }

    @Test
    fun `여러 대상의 크기를 합친다`() = runTest {
        val a = temp.newFile("a.bin").apply { writeBytes(ByteArray(5)) }
        val dir = temp.newFolder("d").apply { resolve("b.bin").writeBytes(ByteArray(7)) }

        assertEquals(IoResult.Success(SizeMeasurement.Complete(12)), dataSource.measureSize(listOf(a.absolutePath, dir.absolutePath)))
    }

    @Test
    fun `읽지 못한 대상은 0으로 치지 않고 하한으로 알린다`() = runTest {
        val present = temp.newFile("a.bin").apply { writeBytes(ByteArray(5)) }
        val missing = temp.root.resolve("missing")

        val measurement = (dataSource.measureSize(listOf(present.absolutePath, missing.absolutePath)) as IoResult.Success).value

        measurement as SizeMeasurement.LowerBound
        assertEquals(5, measurement.bytes)
        assertEquals(listOf(missing.absolutePath), measurement.unreadable.map { it.path })
    }

    @Test
    fun `읽을 수 없는 하위 폴더는 하한으로 알린다`() = runTest {
        val root = temp.newFolder("root")
        root.resolve("a.bin").writeBytes(ByteArray(10))
        val locked = root.resolve("locked").apply { mkdirs(); resolve("hidden.bin").writeBytes(ByteArray(99)) }
        assumeTrue(locked.setReadable(false) && !locked.canRead())
        try {
            val measurement = (dataSource.measureSize(listOf(root.absolutePath)) as IoResult.Success).value

            measurement as SizeMeasurement.LowerBound
            assertEquals(10, measurement.bytes)
            assertEquals(listOf(locked.absolutePath), measurement.unreadable.map { it.path })
        } finally {
            locked.setReadable(true)
        }
    }

    @Test
    fun `트리 안의 링크는 따라가지 않아 상위를 가리키는 링크가 있어도 끝난다`() = runTest {
        val root = temp.newFolder("root")
        root.resolve("a.bin").writeBytes(ByteArray(10))
        assumeSymlink(root.resolve("loop"), root)

        assertEquals(IoResult.Success(SizeMeasurement.Complete(10)), dataSource.measureSize(listOf(root.absolutePath)))
    }

    @Test
    fun `측정 대상 자신이 링크면 링크가 가리키는 폴더를 잰다`() = runTest {
        val target = temp.newFolder("target").apply { resolve("a.bin").writeBytes(ByteArray(10)) }
        val link = temp.root.resolve("link")
        assumeSymlink(link, target)

        assertEquals(IoResult.Success(SizeMeasurement.Complete(10)), dataSource.measureSize(listOf(link.absolutePath)))
    }

    @Test
    fun `끊긴 링크인 측정 대상은 하한으로 알린다`() = runTest {
        val link = temp.root.resolve("broken")
        assumeSymlink(link, temp.root.resolve("gone"))

        val measurement = (dataSource.measureSize(listOf(link.absolutePath)) as IoResult.Success).value

        assertTrue(measurement is SizeMeasurement.LowerBound)
    }

    @Test
    fun `측정 중 취소되면 다음 방문에서 멈춘다`() {
        val root = temp.newFolder("root").apply { resolve("a.bin").writeBytes(ByteArray(1)) }
        val cancelled = Job().apply { cancel() }

        assertThrows(CancellationException::class.java) {
            Files.walkFileTree(root.toPath(), LocalFileInfoDataSource.SizeVisitor(cancelled))
        }
    }

    @Test
    fun `속성은 지금 디스크의 종류와 수정 시각이다`() = runTest {
        val file = temp.newFile("a.txt").apply { setLastModified(1_000_000_000_000) }
        val dir = temp.newFolder("d")

        assertEquals(
            IoResult.Success(ItemAttributes(isDirectory = false, lastModifiedMillis = file.lastModified())),
            dataSource.readAttributes(file.absolutePath)
        )
        assertEquals(true, (dataSource.readAttributes(dir.absolutePath) as IoResult.Success).value.isDirectory)
    }

    @Test
    fun `그사이 없어진 항목의 속성은 실패다`() = runTest {
        assertTrue(dataSource.readAttributes(temp.root.resolve("missing").absolutePath) is IoResult.ItemFailed)
    }

    @Test
    fun `하위 항목 수는 바로 아래 항목만 센다`() = runTest {
        val root = temp.newFolder("root")
        root.resolve("a.bin").writeText("a")
        root.resolve("sub").mkdirs()
        root.resolve("sub/b.bin").writeText("b")

        assertEquals(IoResult.Success(2), dataSource.countChildren(root.absolutePath))
    }

    @Test
    fun `읽지 못한 폴더의 하위 항목 수는 0이 아니라 실패다`() = runTest {
        assertEquals(IoResult.ItemFailed(FailureReason.FolderNotListed(ListingRefusal.NOT_FOUND)), dataSource.countChildren(temp.root.resolve("missing").absolutePath))
    }

    @Test
    fun `폴더가 아닌 항목의 하위 항목 수는 그 원인을 적은 실패다`() = runTest {
        val file = temp.newFile("a.txt")

        assertEquals(IoResult.ItemFailed(FailureReason.FolderNotListed(ListingRefusal.NOT_FOLDER)), dataSource.countChildren(file.absolutePath))
    }

    @Test
    fun `하위 항목을 읽는 도중의 입출력 실패는 예외가 아니라 그 원인을 적은 실패다`() = runTest {
        val failing = LocalFileInfoDataSource(Dispatchers.IO) { FailingDirectoryStream(IOException("EIO")) }

        assertEquals(IoResult.ItemFailed(FailureReason.IoFailed("EIO")), failing.countChildren(temp.root.absolutePath))
    }

    @Test
    fun `하위 항목을 읽는 도중의 입출력 실패에 메시지가 없으면 예외 이름을 적은 실패다`() = runTest {
        val failing = LocalFileInfoDataSource(Dispatchers.IO) { FailingDirectoryStream(IOException()) }

        assertEquals(IoResult.ItemFailed(FailureReason.IoFailed("IOException")), failing.countChildren(temp.root.absolutePath))
    }

    @Test
    fun `특수 파일은 크기 0으로 치고 하한으로 알리지 않는다`() {
        val visitor = LocalFileInfoDataSource.SizeVisitor(Job())

        visitor.visitFile(temp.root.toPath().resolve("fifo"), SpecialFileAttributes)

        assertEquals(SizeMeasurement.Complete(0), visitor.result())
    }

    @Test
    fun `링크의 속성은 링크가 가리키는 대상의 것이다`() = runTest {
        val target = temp.newFolder("target")
        val link = temp.root.resolve("link")
        assumeSymlink(link, target)

        assertEquals(true, (dataSource.readAttributes(link.absolutePath) as IoResult.Success).value.isDirectory)
    }

    @Test
    fun `끊긴 링크의 속성은 실패다`() = runTest {
        val broken = temp.root.resolve("broken")
        assumeSymlink(broken, temp.root.resolve("gone"))

        assertTrue(dataSource.readAttributes(broken.absolutePath) is IoResult.ItemFailed)
    }

    private object SpecialFileAttributes : BasicFileAttributes {
        override fun lastModifiedTime(): FileTime = FileTime.fromMillis(0)
        override fun lastAccessTime(): FileTime = FileTime.fromMillis(0)
        override fun creationTime(): FileTime = FileTime.fromMillis(0)
        override fun isRegularFile() = false
        override fun isDirectory() = false
        override fun isSymbolicLink() = false
        override fun isOther() = true
        override fun size() = 5L
        override fun fileKey(): Any? = null
    }

    private class FailingDirectoryStream(private val failure: IOException) : DirectoryStream<Path> {
        override fun iterator(): MutableIterator<Path> = object : MutableIterator<Path> {
            override fun hasNext(): Boolean = throw DirectoryIteratorException(failure)
            override fun next(): Path = throw DirectoryIteratorException(failure)
            override fun remove() = throw UnsupportedOperationException()
        }

        override fun close() = Unit
    }
}
