package com.todokanai.composepracticenew.ui.model

enum class ArchiveSelectMode {
    NONE,

    MULTI_SELECT,

    MOVING,
}

fun ArchiveSelectMode.clickActionOf(row: ArchiveEntryRow): ItemClickAction = when (this) {
    ArchiveSelectMode.MULTI_SELECT -> ItemClickAction.TOGGLE
    ArchiveSelectMode.NONE, ArchiveSelectMode.MOVING -> opensFolderOnly(row)
}

private fun opensFolderOnly(row: ArchiveEntryRow): ItemClickAction = when (row.kind) {
    ArchiveEntryRowKind.FOLDER -> ItemClickAction.OPEN
    ArchiveEntryRowKind.FILE,
    ArchiveEntryRowKind.ENCRYPTED_FILE,
    ArchiveEntryRowKind.LINK,
    ArchiveEntryRowKind.UNSAFE_PATH -> ItemClickAction.IGNORE
}
