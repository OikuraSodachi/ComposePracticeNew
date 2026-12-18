package com.todokanai.composepracticenew.datasource

import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView

internal fun assumeUnlistable(folder: File) {
    if (!(folder.setReadable(false) && folder.listFiles() == null)) denyListingByAcl(folder)
    assumeTrue(folder.listFiles() == null)
}

internal fun restoreListable(folder: File) {
    if (!folder.exists()) return
    folder.setReadable(true)
    val view = aclViewOf(folder) ?: return
    view.acl = view.acl.filterNot(::isListingDenial)
}

private fun denyListingByAcl(folder: File) {
    val view = aclViewOf(folder) ?: return
    val denial = AclEntry.newBuilder()
        .setType(AclEntryType.DENY)
        .setPrincipal(view.owner)
        .setPermissions(AclEntryPermission.LIST_DIRECTORY)
        .build()
    view.acl = listOf(denial) + view.acl
}

private fun aclViewOf(folder: File): AclFileAttributeView? =
    Files.getFileAttributeView(folder.toPath(), AclFileAttributeView::class.java)

private fun isListingDenial(entry: AclEntry): Boolean =
    entry.type() == AclEntryType.DENY && AclEntryPermission.LIST_DIRECTORY in entry.permissions()
