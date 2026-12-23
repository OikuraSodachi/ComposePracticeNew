package com.todokanai.composepracticenew.model

class NonEmptySet<out T> private constructor(private val elements: Set<T>) : Set<T> by elements {

    override fun equals(other: Any?): Boolean = elements == other

    override fun hashCode(): Int = elements.hashCode()

    override fun toString(): String = elements.toString()

    companion object {
        internal fun <T> copyOrNull(source: Set<T>): NonEmptySet<T>? = source.toSet().takeIf { it.isNotEmpty() }?.let(::NonEmptySet)
    }
}

/** 순서를 유지한 사본을 만든다. */
fun <T> Set<T>.toNonEmptySetOrNull(): NonEmptySet<T>? = NonEmptySet.copyOrNull(this)
