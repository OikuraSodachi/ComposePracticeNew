package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.repository.StorageNameMatching
import com.todokanai.composepracticenew.repository.StorageNameRules

internal object NoStorageNameRules : StorageNameRules {
    override fun violationsOf(fullName: String, location: String): Set<FileNameError> = emptySet()
}

internal class RecordingStorageNameRules(private val violations: Set<FileNameError> = emptySet()) : StorageNameRules {
    val calls = mutableListOf<Pair<String, String>>()

    override fun violationsOf(fullName: String, location: String): Set<FileNameError> {
        calls += fullName to location
        return violations
    }
}

internal class RecordingCaseInsensitiveNameMatching : StorageNameMatching {
    val locations = mutableListOf<String>()

    override fun matchKeyOf(name: String, location: String): String {
        locations += location
        return name.lowercase()
    }
}
