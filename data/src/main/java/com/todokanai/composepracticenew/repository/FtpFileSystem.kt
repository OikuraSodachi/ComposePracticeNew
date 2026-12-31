package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.ftp.FtpSessionManager
import com.todokanai.composepracticenew.data.ftp.FtpUri
import com.todokanai.composepracticenew.data.ftp.ListedItem
import com.todokanai.composepracticenew.data.ftp.isEncodable
import com.todokanai.composepracticenew.data.ftp.isFtpUri
import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.NameLocation
import com.todokanai.composepracticenew.model.map
import com.todokanai.fileexplorer.defaultDisplayName
import javax.inject.Inject

class FtpFileSystem @Inject internal constructor(
    private val sessions: FtpSessionManager
) : NavigableFileSystem, PathRuleFileSystem, NameRuleFileSystem, NameMatchFileSystem {
    override fun handles(path: String): Boolean = isFtpUri(path)

    override suspend fun listFiles(path: String): IoResult<ListedDirectory> =
        sessions.withBrowsingSession { parts -> parts.listing.listFiles(FtpUri(path)) }.map { items ->
            ListedDirectory(
                entries = items.mapNotNull { (it as? ListedItem.Entry)?.entry },
                unreadable = items.mapNotNull { (it as? ListedItem.Unreadable)?.failureReason }
            )
        }

    override fun getParent(path: String): String? = FtpUri(path).parent?.value
    override fun displayName(path: String): String = defaultDisplayName(path)
    override fun nameViolationsOf(fullName: String, location: NameLocation): Set<FileNameError> =
        nameByteLimitViolations(fullName) + encodingViolations(fullName)

    private fun encodingViolations(fullName: String): Set<FileNameError> {
        val encoding = sessions.currentEncoding() ?: return emptySet()
        return if (isEncodable(fullName, encoding)) emptySet() else setOf(FileNameError.NOT_ENCODABLE)
    }

    override fun nameMatchKeyOf(name: String, location: String): String = caseAndNormalizationInsensitiveKey(name)
    override suspend fun resolveNavigationPath(path: String): IoResult<String> = IoResult.Success(FtpUri.of(path).value)
}
