package com.todokanai.composepracticenew.datasource

internal sealed interface ZipEntryEdit {

    data object Keep : ZipEntryEdit

    data object Remove : ZipEntryEdit

    data class Rename(val path: String) : ZipEntryEdit
}

internal class ZipEditPlan(val edits: List<ZipEntryEdit>) {
    val isEmpty: Boolean get() = edits.all { it == ZipEntryEdit.Keep }
}

internal val ArchiveEntryInfo.isFolder: Boolean get() = kind == ArchiveEntryKind.FOLDER
