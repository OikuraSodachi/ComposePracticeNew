package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ArchiveFolderPath
import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import com.todokanai.composepracticenew.repository.WriteConflictResolver
import net.lingala.zip4j.model.FileHeader

internal data class PlannedWrite(val target: String, val source: ArchiveSource)

internal data class AppendPlan(val writes: List<PlannedWrite>, val existingEdits: ZipEditPlan)

internal suspend fun appendPlanOf(
    entries: List<ArchiveSource>,
    headers: List<FileHeader>,
    folderPath: ArchiveFolderPath,
    archiveName: String,
    resolveConflict: WriteConflictResolver
): AppendPlan {
    val names = ExistingNames.of(headers)
    val prefix = prefixOf(folderPath)
    val writes = LinkedHashMap<String, PlannedWrite>()
    val removals = mutableSetOf<Int>()
    val skippedFolders = mutableListOf<String>()
    entries.forEach { entry ->
        if (skippedFolders.any { entry.name.startsWith("$it/") }) return@forEach
        val target = prefix + entry.name
        val existing = names.kindOf(target)
        when (existing) {
            null -> writes[target] = PlannedWrite(target, entry)
            ExistingKind.FOLDER -> when (entry) {
                is ArchiveSource.Folder -> Unit
                is ArchiveSource.Regular -> resolveConflict.resolve(zipWriteConflictOf(target, archiveName, WriteConflictKind.TypeMismatch))
            }
            ExistingKind.FILE -> when (entry) {
                is ArchiveSource.Folder -> {
                    resolveConflict.resolve(zipWriteConflictOf(target, archiveName, WriteConflictKind.TypeMismatch))
                    skippedFolders += entry.name
                }
                is ArchiveSource.Regular -> if (resolveConflict.resolve(zipWriteConflictOf(target, archiveName, WriteConflictKind.File)) == ConflictChoice.PROCEED) {
                    removals += names.fileIndicesOf(target)
                    writes[target] = PlannedWrite(target, entry)
                }
            }
        }
        if (existing == null) names.add(target, entry is ArchiveSource.Folder)
    }
    return AppendPlan(writes.values.toList(), ZipEditPlan(headers.indices.map { if (it in removals) ZipEntryEdit.Remove else ZipEntryEdit.Keep }))
}

private fun prefixOf(folderPath: ArchiveFolderPath): String = folderPath.names.joinToString("") { "$it/" }

internal fun zipWriteConflictOf(target: String, archiveName: String, kind: WriteConflictKind): WriteConflict {
    val parent = target.substringBeforeLast('/', missingDelimiterValue = "")
    return WriteConflict(target.substringAfterLast('/'), if (parent.isEmpty()) archiveName else "$archiveName/$parent", kind)
}

private enum class ExistingKind { FILE, FOLDER }

private class ExistingNames(private val files: MutableMap<String, MutableList<Int>>, private val folders: MutableSet<String>) {

    fun kindOf(target: String): ExistingKind? = when {
        target in files -> ExistingKind.FILE
        target in folders -> ExistingKind.FOLDER
        else -> null
    }

    fun fileIndicesOf(target: String): List<Int> = files[target].orEmpty()

    fun add(target: String, isFolder: Boolean) {
        if (isFolder) folders += target else files.getOrPut(target) { mutableListOf() }
        folders += parentsOf(target)
    }

    companion object {
        fun of(headers: List<FileHeader>): ExistingNames {
            val names = ExistingNames(HashMap(), HashSet())
            headers.forEachIndexed { index, header ->
                val path = extractionSegmentsOf(header.fileName)?.joinToString("/") ?: return@forEachIndexed
                when (zipEntryKindOf(header)) {
                    ArchiveEntryKind.FOLDER, ArchiveEntryKind.FOLDER_WITH_CONTENT -> names.folders += path
                    ArchiveEntryKind.FILE, ArchiveEntryKind.LINK -> names.files.getOrPut(path) { mutableListOf() } += index
                }
                names.folders += parentsOf(path)
            }
            return names
        }

        private fun parentsOf(path: String): List<String> {
            val segments = path.split('/')
            return (1 until segments.size).map { segments.subList(0, it).joinToString("/") }
        }
    }
}
