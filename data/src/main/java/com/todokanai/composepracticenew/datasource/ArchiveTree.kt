package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveEntry
import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveFolder

internal fun archiveTreeOf(entries: List<ArchiveEntryInfo>): ArchiveFolder {
    val root = FolderNode(name = "", lastModifiedMillis = null)
    val created = mutableListOf(root)
    entries.forEachIndexed { index, entry ->
        val segments = extractionSegmentsOf(entry.path)
        if (segments == null) {
            root.items += Item.Leaf(ArchiveEntry.UnsafePath(entry.path, entry.sizeBytes, entry.lastModifiedMillis, ArchiveEntryKey.UnsafePath(index)))
            return@forEachIndexed
        }
        val key = ArchiveEntryKey.Item(index)
        val parent = segments.dropLast(1).fold(root) { folder, name -> folder.childFolder(name, created) }
        val name = segments.last()
        when (entry.kind) {
            ArchiveEntryKind.FOLDER, ArchiveEntryKind.FOLDER_WITH_CONTENT ->
                parent.childFolder(name, created).apply { lastModifiedMillis = entry.lastModifiedMillis ?: lastModifiedMillis }
            ArchiveEntryKind.FILE -> parent.items += Item.Leaf(ArchiveEntry.File(name, entry.sizeBytes, entry.lastModifiedMillis, entry.isEncrypted, key))
            ArchiveEntryKind.LINK -> parent.items += Item.Leaf(ArchiveEntry.Link(name, entry.sizeBytes, entry.lastModifiedMillis, key))
        }
    }
    for (node in created.asReversed()) node.result = ArchiveFolder(node.items.map(Item::toEntry))
    return checkNotNull(root.result)
}

private class FolderNode(val name: String, var lastModifiedMillis: Long?) {
    val items = mutableListOf<Item>()

    private val folders = HashMap<String, FolderNode>()

    var result: ArchiveFolder? = null

    fun childFolder(name: String, created: MutableList<FolderNode>): FolderNode =
        folders.getOrPut(name) {
            FolderNode(name, lastModifiedMillis = null).also {
                items += Item.Sub(it)
                created += it
            }
        }
}

private sealed interface Item {
    fun toEntry(): ArchiveEntry

    class Leaf(val entry: ArchiveEntry) : Item {
        override fun toEntry(): ArchiveEntry = entry
    }

    class Sub(val node: FolderNode) : Item {
        override fun toEntry(): ArchiveEntry = ArchiveEntry.Folder(
            node.name,
            node.lastModifiedMillis,
            checkNotNull(node.result) { "하위 폴더가 먼저 변환되지 않았다" },
            ArchiveEntryKey.Folder(node.name)
        )
    }
}
