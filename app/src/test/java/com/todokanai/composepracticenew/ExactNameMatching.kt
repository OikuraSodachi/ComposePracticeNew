package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.repository.StorageNameMatching

internal object ExactNameMatching : StorageNameMatching {
    override fun matchKeyOf(name: String, location: String): String = name
}
