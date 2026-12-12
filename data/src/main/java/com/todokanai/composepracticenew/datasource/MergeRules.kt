package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason

/** 이름 변경의 덮어쓰기·합치기에서 한 자리에 놓인 항목의 종류. 저장소마다 자기 종류를 이 값으로 바꿔 [mergeActionOf]에 넘긴다. */
internal enum class MergeEntryKind {
    FILE,
    FOLDER,

    LINK,
}

internal sealed interface MergeAction {
    data object Move : MergeAction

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

/** 링크는 합치기·덮어쓰기에 끼면 자리가 비어 있어도 실패한다 — 링크를 따라 다른 곳을 바꾸지 않도록. */
internal fun mergeActionOf(moving: MergeEntryKind, existing: MergeEntryKind?): MergeAction = when (moving) {
    MergeEntryKind.LINK -> MergeAction.LinkInvolved
    MergeEntryKind.FILE -> when (existing) {
        null -> MergeAction.Move
        MergeEntryKind.FILE -> MergeAction.Replace
        MergeEntryKind.FOLDER -> MergeAction.KindMismatch
        MergeEntryKind.LINK -> MergeAction.LinkInvolved
    }
    MergeEntryKind.FOLDER -> when (existing) {
        null -> MergeAction.Move
        MergeEntryKind.FOLDER -> MergeAction.MergeInto
        MergeEntryKind.FILE -> MergeAction.KindMismatch
        MergeEntryKind.LINK -> MergeAction.LinkInvolved
    }
}
