package com.todokanai.composepracticenew.viewmodel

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

    private fun newestStarted(startedIds: Set<Int>): Int? = startedIds.maxOrNull()
}
