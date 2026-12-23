package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NameLocation
import com.todokanai.composepracticenew.repository.StorageNameMatching
import com.todokanai.composepracticenew.repository.StorageNameRules

internal object NoStorageNameRules : StorageNameRules {
    override fun violationsOf(fullName: String, location: NameLocation): Set<FileNameError> = emptySet()
}

internal class RecordingStorageNameRules(private val violations: Set<FileNameError> = emptySet()) : StorageNameRules {
    val calls = mutableListOf<Pair<String, NameLocation>>()

    override fun violationsOf(fullName: String, location: NameLocation): Set<FileNameError> {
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
