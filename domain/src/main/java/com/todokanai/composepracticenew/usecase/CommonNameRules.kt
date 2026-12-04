package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileNameError

/**
 * 앱이 모든 저장소(압축 파일 안 포함)에 강제하는 이름 공통 규칙. 저장소의 제약은 따로 판정한다([FileNameUseCase], [ArchiveEditUseCase]).
 * 앞뒤 공백은 잘라내지 않고 거부하며, 이름 중간의 공백은 허용한다. 확장자 변경(예: "a.txt" → "a.md")과 이름 중간의 '.'은 허용한다.
 */
internal object CommonNameRules {

    /**
     * [name]이 어긴 공통 규칙을 구한다.
     * @param name 사용자가 입력한 이름(확장자 포함)
     * @return 위반한 규칙의 집합. 비어 있으면 공통 규칙을 지킨다
     */
    fun violationsOf(name: String): Set<FileNameError> = buildSet {
        if (name.isBlank()) add(FileNameError.BLANK)
        else if (hasLeadingOrTrailingWhitespace(name)) add(FileNameError.LEADING_OR_TRAILING_WHITESPACE)
        if (name.any(::isPathSeparator)) add(FileNameError.CONTAINS_PATH_SEPARATOR)
        if (name.any(::isControlChar)) add(FileNameError.CONTAINS_CONTROL_CHAR)
        if (isReservedName(name)) add(FileNameError.RESERVED_NAME)
    }

    /**
     * 첫 글자나 마지막 글자가 공백 문자인지 판별한다. 공백뿐인 이름은 [FileNameError.BLANK]로 따로 다룬다.
     * @param name 공백뿐이 아닌(비어 있지 않은) 검사 대상 이름
     * @return 앞이나 뒤에 공백이 있으면 true
     */
    private fun hasLeadingOrTrailingWhitespace(name: String): Boolean =
        name.first().isWhitespace() || name.last().isWhitespace()

    /**
     * 경로 구분자인지 판별한다.
     * @param c 검사할 문자
     * @return '/' 또는 '\'이면 true
     */
    private fun isPathSeparator(c: Char): Boolean = c == '/' || c == '\\'

    /**
     * 화면에 보이지 않으면서 이름을 보이는 모습과 다르게 만들거나 줄을 바꾸는 제어 문자인지 판별한다.
     * @param c 검사할 문자
     * @return 제어 문자(C0·DEL·C1), 글자 방향 제어 문자([Chars.BIDI_CONTROLS]), 줄·문단 구분자([Chars.LINE_SEPARATORS])이면 true
     */
    private fun isControlChar(c: Char): Boolean {
        // 폭 없는 문자(ZWJ U+200D, ZWNJ U+200C 등)는 이모지·일부 문자 체계의 정상 이름에 쓰이므로 거부하지 않는다 — Unicode Cf 범주 전체를 거부하지 않는 이유다.
        return c.isISOControl() || c in Chars.BIDI_CONTROLS || c in Chars.LINE_SEPARATORS
    }

    /**
     * 이름 전체가 '.' 또는 '..'인지 판별한다.
     * @param name 검사할 이름
     * @return 현재·상위 디렉터리를 뜻하는 예약 이름이면 true
     */
    private fun isReservedName(name: String): Boolean = name == "." || name == ".."

    /** 공통 규칙이 거부하는 문자 묶음. */
    private object Chars {
        /**
         * 글자 방향 제어 문자(Unicode PropList의 Bidi_Control 속성 전체).
         * 이름에 들어가면 "report[U+202E]fdp.apk"가 화면에 "reportkpa.pdf"로 보이는 것처럼 실제 확장자를 위장할 수 있다.
         */
        val BIDI_CONTROLS: Set<Char> = setOf('\u061C', '\u200E', '\u200F') + ('\u202A'..'\u202E') + ('\u2066'..'\u2069')

        /** 줄 구분자(U+2028)와 문단 구분자(U+2029). 제어 문자인 '\n'처럼 화면에서 줄을 바꾼다. */
        val LINE_SEPARATORS: Set<Char> = setOf('\u2028', '\u2029')
    }
}
