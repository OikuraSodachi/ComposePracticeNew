package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import net.lingala.zip4j.model.FileHeader

internal data class PlannedWrite(val target: String, val source: ArchiveSource)

internal data class AppendPlan(val writes: List<PlannedWrite>, val replacedFileHeaderNames: List<String>)

/**
 * @param entries 넣을 항목. 폴더 항목이 그 하위 항목보다 앞에 와야 한다 — 건너뛴 폴더의 안쪽을 앞에서 모은 폴더 이름으로 가린다.
 */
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
                // 폴더끼리는 합친다 — 이미 있는 폴더 항목을 다시 쓰지 않는다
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

/** 자리는 내용 보기·압축 해제와 같은 판정([extractionSegmentsOf])으로 정한다 — 화면에 보인 폴더·이름과 같은 자리에서 겹침을 찾도록(`./a/b`도 `a` 폴더의 `b`). 다른 항목의 경로에만 나타나는 폴더도 담는다 — 폴더 항목 없이 만든 ZIP도 많기 때문이다. */
private class ExistingNames(private val files: MutableMap<String, MutableList<String>>, private val folders: MutableSet<String>) {

    fun kindOf(target: String): ExistingKind? = when {
        target in files -> ExistingKind.FILE
        target in folders -> ExistingKind.FOLDER
        else -> null
    }

    /** [target] 자리 원본 파일 항목의 원래 이름 모두(덮어쓸 때 모두 지운다 — 하나라도 남으면 옛 내용이 같은 자리에 남는다). */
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
