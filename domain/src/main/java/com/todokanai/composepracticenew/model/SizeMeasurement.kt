package com.todokanai.composepracticenew.model

sealed interface SizeMeasurement {

    val bytes: Long

    data class Complete(override val bytes: Long) : SizeMeasurement

    data class LowerBound(override val bytes: Long, val unreadable: List<FailedItem>) : SizeMeasurement {
        init {
            require(unreadable.isNotEmpty()) { "읽지 못한 항목이 없는 하한은 만들 수 없다" }
        }
    }
}
