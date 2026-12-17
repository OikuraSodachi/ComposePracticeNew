package com.todokanai.composepracticenew.model

sealed interface SizeMeasurement {

    val bytes: Long

    data class Complete(override val bytes: Long) : SizeMeasurement

    /** 일부 하위 항목을 읽지 못해, 읽은 항목만 더한 하한이다. [unreadable]는 비어 있지 않아야 한다. */
    data class LowerBound(override val bytes: Long, val unreadable: List<FailedItem>) : SizeMeasurement {
        init {
            require(unreadable.isNotEmpty()) { "읽지 못한 항목이 없는 하한은 만들 수 없다" }
        }
    }
}
