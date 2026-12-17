package com.todokanai.composepracticenew.model

internal data class DestinationConflicts<T>(val destinationPath: String, val conflicts: List<T>)
