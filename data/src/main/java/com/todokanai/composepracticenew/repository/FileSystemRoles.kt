package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NameLocation

interface PathHandlingFileSystem {
    fun handles(path: String): Boolean
}

interface NavigableFileSystem : PathHandlingFileSystem {
    suspend fun listFiles(path: String): IoResult<ListedDirectory>

    suspend fun resolveNavigationPath(path: String): IoResult<String>
}

interface PathRuleFileSystem : PathHandlingFileSystem {
    fun getParent(path: String): String?

    fun displayName(path: String): String
}

interface NameRuleFileSystem : PathHandlingFileSystem {
    fun nameViolationsOf(fullName: String, location: NameLocation): Set<FileNameError>
}

interface NameMatchFileSystem : PathHandlingFileSystem {
    fun nameMatchKeyOf(name: String, location: String): String
}
