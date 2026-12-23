package com.todokanai.composepracticenew.model

/**
 * 한 번에 풀 아카이브 하나.
 * @param openPath 아카이브를 여는 경로. 분할 압축이면 첫 볼륨
 */
data class UnzipTarget(val openPath: String)
