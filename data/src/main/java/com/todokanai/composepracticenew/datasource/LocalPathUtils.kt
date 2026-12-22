package com.todokanai.composepracticenew.datasource

import java.io.File
import kotlin.io.path.invariantSeparatorsPathString

internal fun File.slashRelativePathOf(entry: File): String = toPath().relativize(entry.toPath()).invariantSeparatorsPathString
