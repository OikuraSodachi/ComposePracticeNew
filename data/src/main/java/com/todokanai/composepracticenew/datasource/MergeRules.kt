package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.FailureReason

/** 이름 변경의 덮어쓰기·합치기에서 한 자리에 놓인 항목의 종류. 저장소마다 자기 종류를 이 값으로 바꿔 [mergeActionOf]에 넘긴다. */
internal enum class MergeEntryKind {
    /** 파일. */
    FILE,

    /** 폴더. */
    FOLDER,

    /** 링크(지원 범위 밖, 합치거나 덮어쓰지 않는다). */
    LINK,
}

/** 덮어쓰기·합치기에서 옮길 항목 하나를 그 자리에서 어떻게 다룰지. */
internal sealed interface MergeAction {
    /** 자리가 비어 있어 그대로 옮긴다. */
    data object Move : MergeAction

    /** 기존 파일을 교체한다. */
    data object Replace : MergeAction

    /** 두 폴더를 합친다 — 안의 항목마다 다시 정한다. */
    data object MergeInto : MergeAction

    /** 합칠 수 없어 아무것도 바꾸지 않고 실패한다. */
    sealed interface Blocked : MergeAction {
        /**
         * 실패 원인을 만든다.
         * @param location 실패 자리(합쳐지는 쪽 이름부터의 '/' 구분 경로)
         * @return 실패 원인
         */
        fun reasonAt(location: String): FailureReason
    }

    /** 파일과 폴더가 같은 자리에 놓인다. */
    data object KindMismatch : Blocked {
        override fun reasonAt(location: String): FailureReason = FailureReason.KindConflict(location)
    }

    /** 링크가 낀다. */
    data object LinkInvolved : Blocked {
        override fun reasonAt(location: String): FailureReason = FailureReason.UnsupportedLink(location)
    }
}

/**
 * 이름 변경을 덮어쓰기로 실행할 때(같은 이름의 항목이 있다), 옮길 항목 하나를 그 자리의 기존 항목에 따라 어떻게 다룰지 정한다. 로컬과 압축 파일이 같은 규칙을 쓴다.
 * 파일 위의 파일은 교체하고, 폴더 위의 폴더는 합친다. 종류가 다르면 실패한다. 링크는 합치기·덮어쓰기에 끼면 자리가 비어 있어도 실패한다 — 링크를 따라 다른 곳을 바꾸지 않도록.
 * @param moving 옮길 항목의 종류
 * @param existing 그 자리에 있는 기존 항목의 종류. 비어 있으면 null
 * @return 다루는 방법
 */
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
