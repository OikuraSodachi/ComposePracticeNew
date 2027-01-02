package com.todokanai.composepracticenew.model

@JvmInline
value class ArchivePassword(val value: String) {

    init {
        require(value.isNotEmpty()) { "압축 파일의 비밀번호는 비어 있을 수 없습니다" }
    }

    override fun toString(): String = "***"
}
