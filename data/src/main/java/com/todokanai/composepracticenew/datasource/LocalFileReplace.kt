package com.todokanai.composepracticenew.datasource

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** 실패해도 [target]이 지워진 채 남지 않도록(#432) 교체를 한 번의 rename으로 한다 — 교체하거나 아무것도 바꾸지 않고 실패한다. ATOMIC_MOVE는 파일 시스템을 건너지 못하므로 [target]은 [src]와 같은 파일 시스템에 있어야 한다(아니면 [java.nio.file.AtomicMoveNotSupportedException]). */
internal fun replaceFileAtomically(src: File, target: File) {
    Files.move(src.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
}
