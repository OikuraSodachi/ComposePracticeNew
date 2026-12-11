package com.todokanai.composepracticenew.model

data class PendingNotice<out T>(val id: Long, val content: T)
