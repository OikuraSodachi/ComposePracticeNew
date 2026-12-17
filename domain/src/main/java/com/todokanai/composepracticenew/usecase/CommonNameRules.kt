package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileNameError

internal object CommonNameRules {

    fun violationsOf(name: String): Set<FileNameError> = buildSet {
        if (name.isBlank()) add(FileNameError.BLANK)
        else if (hasLeadingOrTrailingWhitespace(name)) add(FileNameError.LEADING_OR_TRAILING_WHITESPACE)
        if (name.any(::isPathSeparator)) add(FileNameError.CONTAINS_PATH_SEPARATOR)
        if (name.any(::isControlChar)) add(FileNameError.CONTAINS_CONTROL_CHAR)
        if (isReservedName(name)) add(FileNameError.RESERVED_NAME)
    }

    private fun hasLeadingOrTrailingWhitespace(name: String): Boolean =
        name.first().isWhitespace() || name.last().isWhitespace()

    private fun isPathSeparator(c: Char): Boolean = c == '/' || c == '\\'

    private fun isControlChar(c: Char): Boolean {
        return c.isISOControl() || c in Chars.BIDI_CONTROLS || c in Chars.LINE_SEPARATORS
    }

    private fun isReservedName(name: String): Boolean = name == "." || name == ".."

    private object Chars {
        val BIDI_CONTROLS: Set<Char> = setOf('\u061C', '\u200E', '\u200F') + ('\u202A'..'\u202E') + ('\u2066'..'\u2069')

        val LINE_SEPARATORS: Set<Char> = setOf('\u2028', '\u2029')
    }
}
