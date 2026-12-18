package com.todokanai.composepracticenew.datasource

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

internal fun replaceFileAtomically(src: File, target: File) {
    Files.move(src.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
}
