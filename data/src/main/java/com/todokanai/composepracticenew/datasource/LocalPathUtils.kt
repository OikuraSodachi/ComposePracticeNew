package com.todokanai.composepracticenew.datasource

import java.io.File

internal fun File.slashRelativePathOf(entry: File): String = toPath().relativize(entry.toPath()).toString().replace("\\", "/")
