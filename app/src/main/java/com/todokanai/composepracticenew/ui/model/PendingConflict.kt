package com.todokanai.composepracticenew.ui.model

import androidx.compose.runtime.Immutable
import com.todokanai.composepracticenew.model.NameCollision

@Immutable
data class PendingConflict(
    val id: Long,
    val targets: List<FileHolderItem>,
    val conflicts: List<FileHolderItem>,
    val collisions: List<NameCollisionGroup>,
) {
    val canSkip: Boolean get() = conflicts.isNotEmpty() && conflicts.size < targets.size
}

data class NameCollisionGroup(val folderLabel: String?, val names: List<String>) {
    companion object {
        fun from(collision: NameCollision) = NameCollisionGroup(collision.folderLabel, collision.names)
    }
}

enum class ConflictResolution {
    OVERWRITE,
    SKIP,
    CANCEL
}
