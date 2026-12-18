package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import net.lingala.zip4j.model.FileHeader

internal data class PlannedWrite(val target: String, val source: ArchiveSource)

internal data class AppendPlan(val writes: List<PlannedWrite>, val replacedFileHeaderNames: List<String>)

internal fun appendPlanOf(
    entries: List<ArchiveSource>,
    headers: List<FileHeader>,
    folderNames: List<String>,
    archiveName: String,
    ask: (WriteConflict) -> ConflictChoice
): AppendPlan {
    val names = ExistingNames.of(headers)
    val prefix = prefixOf(folderNames)
    val writes = mutableListOf<PlannedWrite>()
    val removals = mutableListOf<String>()
    val skippedFolders = mutableListOf<String>()
    entries.forEach { entry ->
        if (skippedFolders.any { entry.name.startsWith("$it/") }) return@forEach
        val target = prefix + entry.name
        val existing = names.kindOf(target)
        when (existing) {
            null -> writes += PlannedWrite(target, entry)
            ExistingKind.FOLDER -> when (entry) {
                is ArchiveSource.Folder -> Unit
                is ArchiveSource.Regular -> ask(zipWriteConflictOf(target, archiveName, WriteConflictKind.TYPE_MISMATCH))
            }
            ExistingKind.FILE -> when (entry) {
                is ArchiveSource.Folder -> {
                    ask(zipWriteConflictOf(target, archiveName, WriteConflictKind.TYPE_MISMATCH))
                    skippedFolders += entry.name
                }
                is ArchiveSource.Regular -> if (ask(zipWriteConflictOf(target, archiveName, WriteConflictKind.FILE)) == ConflictChoice.PROCEED) {
                    removals += names.fileHeaderNamesOf(target)
                    writes += PlannedWrite(target, entry)
                }
            }
        }
        if (existing == null) names.add(target, entry is ArchiveSource.Folder)
    }
    return AppendPlan(writes, removals)
}

private fun prefixOf(folderNames: List<String>): String = folderNames.joinToString("") { "$it/" }

internal fun zipWriteConflictOf(target: String, archiveName: String, kind: WriteConflictKind): WriteConflict {
    val parent = target.substringBeforeLast('/', missingDelimiterValue = "")
    return WriteConflict(target.substringAfterLast('/'), if (parent.isEmpty()) archiveName else "$archiveName/$parent", kind)
}

private enum class ExistingKind { FILE, FOLDER }

private class ExistingNames(private val files: MutableMap<String, MutableList<String>>, private val folders: MutableSet<String>) {

    fun kindOf(target: String): ExistingKind? = when {
        target in files -> ExistingKind.FILE
        target in folders -> ExistingKind.FOLDER
        else -> null
    }

    fun fileHeaderNamesOf(target: String): List<String> = files[target].orEmpty()

    fun add(target: String, isFolder: Boolean) {
        if (isFolder) folders += target else files.getOrPut(target) { mutableListOf() }
        folders += parentsOf(target)
    }

    companion object {
        fun of(headers: List<FileHeader>): ExistingNames {
            val names = ExistingNames(HashMap(), HashSet())
            headers.forEach { header ->
                val path = extractionSegmentsOf(header.fileName)?.joinToString("/") ?: return@forEach
                if (header.isDirectory) names.folders += path else names.files.getOrPut(path) { mutableListOf() } += header.fileName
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
