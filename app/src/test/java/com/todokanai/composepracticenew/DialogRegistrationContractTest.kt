package com.todokanai.composepracticenew

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogRegistrationContractTest {

    private val mainSourceRoot = File("src/main/java")

    private val dialogImports = listOf(
        "import androidx.compose.material3.AlertDialog",
        "import androidx.compose.material3.BasicAlertDialog",
        "import androidx.compose.ui.window.Dialog"
    )

    private val allowedFiles = setOf("AppAlertDialog.kt", "CustomProgressDialog.kt")

    @Test
    fun `래퍼와 진행률 다이얼로그 밖에서는 다이얼로그 API를 직접 쓰지 않는다`() {
        assertTrue("소스 루트를 찾지 못함: ${mainSourceRoot.absolutePath}", mainSourceRoot.isDirectory)

        val violations = mainSourceRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" && it.name !in allowedFiles }
            .filter { file -> file.useLines { lines -> lines.any { line -> dialogImports.any { line.trim().startsWith(it) } } } }
            .map { it.relativeTo(mainSourceRoot).path }
            .toList()

        assertEquals("AppAlertDialog 대신 다이얼로그 API를 직접 쓰는 파일", emptyList<String>(), violations)
    }
}
