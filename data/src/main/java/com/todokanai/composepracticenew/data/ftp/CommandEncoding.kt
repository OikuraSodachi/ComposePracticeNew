package com.todokanai.composepracticenew.data.ftp

import java.io.IOException
import java.nio.charset.Charset

internal class UnencodableCommandException(val encoding: String) : IOException("$encoding 인코딩으로 적을 수 없는 글자가 있어 명령을 보내지 않았다")

internal fun isEncodable(text: String, encoding: String): Boolean {
    val charset = Charset.forName(encoding)
    return String(text.toByteArray(charset), charset) == text
}
