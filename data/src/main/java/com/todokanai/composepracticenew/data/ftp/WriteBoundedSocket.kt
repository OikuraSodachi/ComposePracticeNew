package com.todokanai.composepracticenew.data.ftp

import java.io.IOException
import java.io.OutputStream
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ScheduledThreadPoolExecutor

internal class WriteBoundedSocket(private val writeTimeoutMillis: Long) : Socket() {

    init {
        require(writeTimeoutMillis > 0) { "writeTimeoutMillis must be positive: $writeTimeoutMillis" }
    }

    @Volatile
    private var writeTimedOut = false

    override fun getOutputStream(): OutputStream = BoundedOutput(super.getOutputStream())

    private inner class BoundedOutput(private val out: OutputStream) : OutputStream() {
        override fun write(b: Int) = bounded { out.write(b) }
        override fun write(b: ByteArray, off: Int, len: Int) = bounded { out.write(b, off, len) }
        override fun flush() = out.flush()
        override fun close() = out.close()
    }

    private inline fun bounded(write: () -> Unit) {
        val deadline = WriteDeadline(watchdog, writeTimeoutMillis) { closeForTimeout() }
        val failure = try {
            write()
            null
        } catch (e: IOException) {
            e
        } finally {
            deadline.finish()
        }
        if (deadline.expired || (failure != null && writeTimedOut)) {
            throw SocketTimeoutException(WRITE_TIMED_OUT_MESSAGE).apply { failure?.let(::initCause) }
        }
        if (failure != null) throw failure
    }

    fun abort() {
        runCatching { setSoLinger(true, 0) }
        runCatching { close() }
    }

    private fun closeForTimeout() {
        writeTimedOut = true
        abort()
    }

    companion object {
        private const val WRITE_TIMED_OUT_MESSAGE = "Write timed out"

        private val watchdog = ScheduledThreadPoolExecutor(1) { task ->
            Thread(task, "ftp-write-timeout").apply { isDaemon = true }
        }.apply { removeOnCancelPolicy = true }
    }
}
