package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileNameParts
import com.todokanai.composepracticenew.model.RenameConflict

internal object ConflictRules {

    fun <T> existingNameConflicts(items: List<T>, destinationNames: List<String>, nameOf: (T) -> String, matchKeyOf: (String) -> String): List<T> {
        val destinationKeys = destinationNames.mapTo(HashSet(), matchKeyOf)
        return items.filter { matchKeyOf(nameOf(it)) in destinationKeys }
    }

    fun sameItemNameGroups(names: List<String>, matchKeyOf: (String) -> String): List<List<String>> =
        names.groupBy(matchKeyOf).values.filter { it.size > 1 }

    fun <T> renameConflict(
        targetIsDirectory: Boolean,
        newName: String,
        siblings: List<T>,
        matchKeyOf: (String) -> String,
        isTarget: (T) -> Boolean,
        nameOf: (T) -> String,
        isDirectoryOf: (T) -> Boolean,
    ): RenameConflict {
        val others = siblings.filterNot(isTarget)
        others.firstOrNull { nameOf(it) == newName }?.let { return conflictBetween(targetIsDirectory, isDirectoryOf(it)) }
        val newKey = matchKeyOf(newName)
        val hasSameTypeMatch = others.any { isDirectoryOf(it) == targetIsDirectory && matchKeyOf(nameOf(it)) == newKey }
        return if (hasSameTypeMatch) conflictBetween(targetIsDirectory, targetIsDirectory) else RenameConflict.NONE
    }

    fun firstFreeBaseName(baseName: String, extension: String, existingNames: List<String>, matchKeyOf: (String) -> String): String {
        val existingKeys = existingNames.mapTo(HashSet(), matchKeyOf)
        val index = generateSequence(0) { it + 1 }.first { index ->
            matchKeyOf(FileNameParts.numbered(baseName, extension, index)) !in existingKeys
        }
        return FileNameParts.numbered(baseName, "", index)
    }

    private fun conflictBetween(sourceIsDirectory: Boolean, existingIsDirectory: Boolean): RenameConflict = when {
        sourceIsDirectory != existingIsDirectory -> RenameConflict.TYPE_MISMATCH
        sourceIsDirectory -> RenameConflict.FOLDER
        else -> RenameConflict.FILE
    }
}
