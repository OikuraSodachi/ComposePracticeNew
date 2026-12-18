package com.todokanai.composepracticenew.datasource

import java.nio.file.Files
import java.nio.file.Path

internal fun walkRootOf(root: Path): Path = if (Files.isSymbolicLink(root)) root.toRealPath() else root
