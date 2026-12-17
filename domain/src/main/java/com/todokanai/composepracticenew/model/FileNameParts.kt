package com.todokanai.composepracticenew.model

object FileNameParts {

    private const val EXTENSION_SEPARATOR = '.'

    private const val HIDDEN_MARK = '.'

    /**
     * 숨김 표시([isHidden])인 첫 글자의 점은 확장자로 나누지 않는다(예: `.bashrc`).
     * @return 확장자의 점 위치. 확장자가 없으면 [name]의 길이
     */
    fun baseNameEnd(name: String): Int {
        val separator = name.lastIndexOf(EXTENSION_SEPARATOR)
        return if (separator < 0 || isHiddenMark(name, separator)) name.length else separator
    }

    private fun isHiddenMark(name: String, index: Int): Boolean = index == 0 && isHidden(name)

    fun extensionOf(name: String): String? = name.substring(baseNameEnd(name)).removePrefix(".").takeIf { it.isNotEmpty() }

    fun isHidden(name: String): Boolean = name.startsWith(HIDDEN_MARK)

    /**
     * 0이면 번호 없이 원래 이름이다.
     * @param extension 점을 포함한 확장자(없으면 빈 문자열)
     * @return `이름확장자` 또는 `이름 (n)확장자`
     */
    fun numbered(baseName: String, extension: String, index: Int): String =
        if (index == 0) "$baseName$extension" else "$baseName ($index)$extension"
}
