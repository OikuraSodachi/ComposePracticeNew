package com.todokanai.composepracticenew.datasource

import java.io.File
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption

/** 원본을 지우기 전에 복사본을 장치에 남기려고 쓴다(#430). 닫은 출력에 불러도 된다 — fsync는 연 기술자가 아니라 파일의 캐시를 기록한다. 폴더는 그 안의 이름(새로 만든 항목)을 기록하며, 폴더를 열 수 없는 OS(Windows)에서는 폴더에 대해 실패한다. */
internal fun forceToDisk(entry: File) {
    val mode = if (entry.isDirectory) StandardOpenOption.READ else StandardOpenOption.WRITE
    FileChannel.open(entry.toPath(), mode).use { it.force(true) }
}
