package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.datasource.LocalFileDataSource
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NameLocation
import com.todokanai.composepracticenew.model.map
import com.todokanai.fileexplorer.defaultDisplayName
import com.todokanai.fileexplorer.defaultParentPath
import javax.inject.Inject

class LocalFileSystem @Inject constructor(
    private val localFiles: LocalFileDataSource,
    private val volumes: StorageVolumeRepository
) : NavigableFileSystem, PathRuleFileSystem, NameRuleFileSystem, NameMatchFileSystem {
    override fun handles(path: String): Boolean = !path.contains(SCHEME_SEPARATOR)
    override suspend fun listFiles(path: String): IoResult<ListedDirectory> = localFiles.listFiles(path).map { ListedDirectory(it, unreadable = emptyList()) }
    override fun getParent(path: String): String? = if (isVolumeRoot(path)) null else defaultParentPath(path)
    override fun displayName(path: String): String = defaultDisplayName(path)
    override fun nameViolationsOf(fullName: String, location: NameLocation): Set<FileNameError> = nameByteLimitViolations(fullName)
    override fun nameMatchKeyOf(name: String, location: String): String = caseAndNormalizationInsensitiveKey(name)
    override suspend fun resolveNavigationPath(path: String): String? =
        if (localFiles.canOpenDirectory(path)) path else null

    private fun isVolumeRoot(path: String): Boolean = volumes.storageList.value.any { it.path == path }

    private companion object {
        const val SCHEME_SEPARATOR = "://"
    }
}
