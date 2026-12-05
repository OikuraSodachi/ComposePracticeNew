package com.todokanai.composepracticenew.datasource

import java.io.File

/**
 * 이 항목 아래 [entry]를 이 항목 기준 '/' 구분 상대 경로로 바꾼다. 자기 자신이면 빈 문자열이다.
 * @param entry 이 항목 자신 또는 그 아래 항목
 * @return '/' 구분 상대 경로
 */
internal fun File.slashRelativePathOf(entry: File): String = toPath().relativize(entry.toPath()).toString().replace("\\", "/")
