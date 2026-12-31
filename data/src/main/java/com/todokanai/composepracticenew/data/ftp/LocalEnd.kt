package com.todokanai.composepracticenew.data.ftp

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** 데이터 연결이 아니라 전송의 로컬 파일 쪽에서 난 실패. */
internal class LocalEndException(cause: IOException) : IOException(cause.message, cause)

internal inline fun <T> atLocalEnd(block: () -> T): T =
    try {
        block()
    } catch (e: IOException) {
        throw LocalEndException(e)
    }

internal class LocalEndInputStream(input: InputStream) : FilterInputStream(input) {

    override fun read(): Int = atLocalEnd { super.read() }

    override fun read(b: ByteArray, off: Int, len: Int): Int = atLocalEnd { super.read(b, off, len) }
}

internal class LocalEndOutputStream(private val output: OutputStream) : OutputStream() {

    override fun write(b: Int) = atLocalEnd { output.write(b) }

    override fun write(b: ByteArray, off: Int, len: Int) = atLocalEnd { output.write(b, off, len) }

    override fun flush() = atLocalEnd { output.flush() }

    override fun close() = atLocalEnd { output.close() }
}
