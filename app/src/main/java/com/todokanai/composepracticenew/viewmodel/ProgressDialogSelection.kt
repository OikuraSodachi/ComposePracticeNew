package com.todokanai.composepracticenew.viewmodel

/** 처음 상태는 [startingWith]로 만든다 — 기본값을 두지 않아, 그때 이미 진행 중인 작업을 모른 채 시작할 수 없다. */
internal data class ProgressDialogSelection(
    val shownId: Int?,
    val knownIds: Set<Int>
) {

    companion object {
        fun startingWith(activeIds: Set<Int>): ProgressDialogSelection =
            ProgressDialogSelection(shownId = null, knownIds = activeIds)
    }

    fun onActiveIdsChanged(activeIds: Set<Int>): ProgressDialogSelection = ProgressDialogSelection(
        shownId = newestStarted(activeIds - knownIds) ?: shownId?.takeIf { it in activeIds },
        knownIds = activeIds
    )

    fun dismiss(instanceId: Int): ProgressDialogSelection =
        if (shownId == instanceId) copy(shownId = null) else this

    fun show(instanceId: Int): ProgressDialogSelection = copy(shownId = instanceId)

    /** 작업 ID는 발급 순서대로 커지므로 가장 큰 ID다. */
    private fun newestStarted(startedIds: Set<Int>): Int? = startedIds.maxOrNull()
}
