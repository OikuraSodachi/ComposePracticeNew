package com.todokanai.composepracticenew.data.ftp

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.OutputStreamWriter

@RunWith(AndroidJUnit4::class)
class CommandEncodingDeviceTest {

    @Test
    fun hangulIsEncodableOnlyWhereTheCharsetHasIt() {
        assertTrue(isEncodable("가.txt", "UTF-8"))
        assertTrue(isEncodable("가.txt", "EUC-KR"))
        assertFalse(isEncodable("가.txt", "ISO-8859-1"))
    }

    @Test
    fun emojiIsEncodableOnlyInUtf8() {
        assertTrue(isEncodable("😀.txt", "UTF-8"))
        assertFalse(isEncodable("😀.txt", "EUC-KR"))
        assertFalse(isEncodable("😀.txt", "ISO-8859-1"))
    }

    @Test
    fun invisibleCharacterDroppedByTheEncoderIsNotEncodable() {
        assertTrue(isEncodable("a\u200B.txt", "UTF-8"))
        assertFalse(isEncodable("a\u200B.txt", "EUC-KR"))
        assertFalse(isEncodable("a\u200B.txt", "ISO-8859-1"))
    }

    @Test
    fun differentEncodableCharactersAreSentAsDifferentBytes() {
        listOf("EUC-KR", "ISO-8859-1").forEach { encoding ->
            val encodable = (0x20..0xFFFF).filterNot { it in 0xD800..0xDFFF }.map { it.toChar().toString() }.filter { isEncodable(it, encoding) }
            val collisions = encodable.groupBy { sentBytes(it, encoding) }.values.filter { it.size > 1 }

            assertTrue("$encoding: ${encodable.size}", encodable.size >= 95)
            assertEquals(encoding, emptyList<List<String>>(), collisions)
        }
    }

    private fun sentBytes(text: String, encoding: String): List<Byte> =
        ByteArrayOutputStream().also { out -> OutputStreamWriter(out, encoding).use { it.write(text) } }.toByteArray().toList()
}
