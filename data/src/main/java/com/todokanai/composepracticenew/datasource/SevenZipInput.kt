package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason
import net.sf.sevenzipjbinding.IInStream
import net.sf.sevenzipjbinding.ISeekableStream
import net.sf.sevenzipjbinding.SevenZipException
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile

internal interface SevenZipVolumeSource {

    val currentVolumeName: String

    fun open(name: String): IInStream?
}

internal sealed class SevenZipInput : SevenZipVolumeSource, Closeable {

    protected val failures = StreamFailureLog()

    val readFailure: Throwable? get() = failures.first

    abstract fun stream(): IInStream

    abstract val missingVolume: String?

    abstract val suppliedVolumeCount: Int

    class SelfLocating(private val first: File) : SevenZipInput() {

        private val opened = LinkedHashMap<String, ConcatenatedInStream>()

        private val supplied = mutableSetOf<String>()

        override val suppliedVolumeCount: Int get() = supplied.size

        override var currentVolumeName: String = first.path
            private set

        override var missingVolume: String? = null
            private set

        override fun stream(): IInStream {
            currentVolumeName = first.path
            missingVolume = null
            supplied.clear()
            failures.clear()
            return streamOf(first)
        }

        override fun open(name: String): IInStream? = failures.record {
            val volume = File(name).let { if (it.isAbsolute) it else File(first.parentFile, name) }
            if (!volume.isFile) {
                if (missingVolume == null) missingVolume = volume.name
                return@record null
            }
            currentVolumeName = volume.path
            streamOf(volume)
        }

        override fun close() = closeAll(opened.values)

        private fun streamOf(file: File): IInStream =
            opened.getOrPut(file.path) { ConcatenatedInStream(listOf(file), failures) }.also {
                it.seek(0, ISeekableStream.SEEK_SET)
                supplied += file.path
            }
    }

    class Numbered(volumes: List<File>) : SevenZipInput() {

        init {
            require(volumes.isNotEmpty()) { "번호 볼륨이 없다" }
        }

        private val joined = ConcatenatedInStream(volumes, failures)

        override val currentVolumeName: String = volumes.first().path

        override val missingVolume: String? = null

        override val suppliedVolumeCount: Int = 1

        override fun stream(): IInStream {
            failures.clear()
            return joined.also { it.seek(0, ISeekableStream.SEEK_SET) }
        }

        override fun open(name: String): IInStream? = null

        override fun close() = joined.close()
    }
}

internal inline fun <T> SevenZipInput.reportingReadFailure(block: () -> T): T =
    try {
        block()
    } catch (e: SevenZipException) {
        throw readFailure ?: e
    }

internal inline fun SevenZipInput.checkingPassword(check: () -> PasswordCheck): PasswordCheck {
    val result = reportingReadFailure(check)
    readFailure?.let { throw it }
    return result
}

internal class ConcatenatedInStream(files: List<File>, private val failures: StreamFailureLog) : IInStream {

    private val names: List<String> = files.map { it.name }

    private val parts: List<RandomAccessFile> = buildList {
        try {
            files.forEach { add(RandomAccessFile(it, "r")) }
        } catch (e: IOException) {
            try {
                closeAll(this)
            } catch (closeFailure: IOException) {
                e.addSuppressed(closeFailure)
            }
            throw e
        }
    }

    private val starts: LongArray = LongArray(parts.size + 1).also { starts ->
        parts.forEachIndexed { i, part -> starts[i + 1] = starts[i] + part.length() }
    }

    private val length: Long get() = starts.last()

    private var position = 0L

    override fun seek(offset: Long, seekOrigin: Int): Long {
        val target = failures.record { seekBaseOf(seekOrigin) } + offset
        if (target < 0) throw SevenZipException("스트림 앞을 가리키는 seek: $target")
        position = target
        return position
    }

    private fun seekBaseOf(seekOrigin: Int): Long = when (seekOrigin) {
        ISeekableStream.SEEK_SET -> 0L
        ISeekableStream.SEEK_CUR -> position
        ISeekableStream.SEEK_END -> length
        else -> throw IllegalArgumentException("알 수 없는 seek 기준: $seekOrigin")
    }

    override fun read(data: ByteArray): Int = failures.record {
        if (data.isEmpty() || position >= length) return@record 0
        val index = partIndexOf(position)
        val offsetInPart = position - starts[index]
        val count = minOf(data.size.toLong(), starts[index + 1] - position).toInt()
        val read = parts[index].run {
            seek(offsetInPart)
            read(data, 0, count)
        }
        if (read <= 0) throw LocalFailureException(FailureReason.ArchiveChangedWhileReading(names[index]))
        position += read
        read
    }

    override fun close() = closeAll(parts)

    private fun partIndexOf(offset: Long): Int = (0 until parts.size).first { offset < starts[it + 1] }
}

internal class StreamFailureLog {

    var first: Throwable? = null
        private set

    fun clear() {
        first = null
    }

    fun <T> record(block: () -> T): T =
        try {
            block()
        } catch (e: Exception) {
            if (first == null) first = e
            throw e as? SevenZipException ?: SevenZipException(e.message, e)
        }
}

internal fun closeAll(closeables: Iterable<Closeable>) {
    var failure: IOException? = null
    for (closeable in closeables) {
        try {
            closeable.close()
        } catch (e: IOException) {
            failure?.addSuppressed(e) ?: run { failure = e }
        }
    }
    failure?.let { throw it }
}
