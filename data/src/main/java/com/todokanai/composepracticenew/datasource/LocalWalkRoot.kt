package com.todokanai.composepracticenew.datasource

import java.nio.file.Files
import java.nio.file.Path

/** walkFileTree는 링크를 따라가지 않게 두면 루트가 링크일 때 그 안을 훑지 않으므로, 루트 자신이 링크면 가리키는 경로로 푼다. */
internal fun walkRootOf(root: Path): Path = if (Files.isSymbolicLink(root)) root.toRealPath() else root
