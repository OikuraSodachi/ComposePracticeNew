package com.todokanai.composepracticenew.model

import java.text.Normalizer

/** 이름에 검색어가 들어 있으면 일치로 보며, 대소문자를 구분하지 않는다. 같은 글자가 조합형(NFD)과 완성형(NFC)으로 다르게 저장돼 있어도 일치로 본다. */
class SearchQuery private constructor(val text: String) {

    private val normalizedText: String = normalized(text)

    fun matches(name: String): Boolean = normalized(name).contains(normalizedText, ignoreCase = true)

    companion object {

        /** 비어 있거나 공백뿐이면 null을 돌려준다. */
        fun of(text: String): SearchQuery? = text.takeIf { it.isNotBlank() }?.let(::SearchQuery)

        private fun normalized(value: String): String =
            if (Normalizer.isNormalized(value, Normalizer.Form.NFC)) value else Normalizer.normalize(value, Normalizer.Form.NFC)
    }
}
