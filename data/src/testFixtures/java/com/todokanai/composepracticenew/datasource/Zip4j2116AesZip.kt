package com.todokanai.composepracticenew.datasource

import java.io.File
import java.util.Base64

/** zip4j 2.11.6이 [PASSWORD]로 암호화해(AES-256) 만든 ZIP. 키를 만드는 구현이 바뀌어도 전에 만든 ZIP이 풀리는지 확인한다. */
internal object Zip4j2116AesZip {
    const val PASSWORD = "비밀번호"
    const val ENTRY_NAME = "a.txt"
    const val CONTENT = "content"

    fun writeTo(file: File): File = file.apply { writeBytes(Base64.getDecoder().decode(BYTES)) }

    private const val BYTES = "UEsDBDMACQhjAAOXnl0AAAAAAAAAAAAAAAAFAAsAYS50eHQBmQcAAgBBRQMIALI1GdRk6Bh0JiyWrjhQOMqoelJ1yednJbmIxb0zyjeEAaEhnHlQSwcIAAAAACUAAAAHAAAAUEsBAjMAMwAJCGMAA5eeXQAAAAAlAAAABwAAAAUACwAAAAAAAAAAAAAAAAAAAGEudHh0AZkHAAIAQUUDCABQSwUGAAAAAAEAAQA+AAAAYwAAAAAA"
}
