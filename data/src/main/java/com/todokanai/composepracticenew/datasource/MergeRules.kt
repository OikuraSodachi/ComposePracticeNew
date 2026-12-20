package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason

internal enum class MergeEntryKind {
    FILE,
    FOLDER,

    LINK,
}

internal sealed interface MergeAction {
    data object Replace : MergeAction

    data object MergeInto : MergeAction

    sealed interface Blocked : MergeAction {
        fun reasonAt(location: String): FailureReason
    }

    data object KindMismatch : Blocked {
        override fun reasonAt(location: String): FailureReason = FailureReason.KindConflict(location)
    }

    data object LinkInvolved : Blocked {
        override fun reasonAt(location: String): FailureReason = FailureReason.UnsupportedLink(location)
    }
}

internal fun mergeActionOf(moving: MergeEntryKind, existing: MergeEntryKind): MergeAction = when (moving) {
    MergeEntryKind.LINK -> MergeAction.LinkInvolved
    MergeEntryKind.FILE -> when (existing) {
        MergeEntryKind.FILE -> MergeAction.Replace
        MergeEntryKind.FOLDER -> MergeAction.KindMismatch
        MergeEntryKind.LINK -> MergeAction.LinkInvolved
    }
    MergeEntryKind.FOLDER -> when (existing) {
        MergeEntryKind.FOLDER -> MergeAction.MergeInto
        MergeEntryKind.FILE -> MergeAction.KindMismatch
        MergeEntryKind.LINK -> MergeAction.LinkInvolved
    }
}

internal fun mergeActionInMergedFolderOf(moving: MergeEntryKind, existing: MergeEntryKind?): MergeAction? = when {
    existing != null -> mergeActionOf(moving, existing)
    moving == MergeEntryKind.LINK -> MergeAction.LinkInvolved
    else -> null
}
