package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.data.progress.ByteProgressTracker
import java.io.File

/** 항목 수집·공간 검사·새 파일 확보·진행 시작/완료 보고는 호출부([LocalArchiveCompression])가 하고, 구현체는 받은 항목을 그 형식으로 쓰기만 한다. 쓰기 실패는 IOException으로 알린다 — 호출부는 IOException만 실패 결과로 바꾼다(localIo). */
interface ArchiveCompressor {

    /** 예외로 끝날 때도 [output]의 출력을 닫은 뒤 던진다 — 호출부가 끝까지 쓰지 못한 [output]을 지우기 때문이다(#427). */
    fun write(entries: List<ArchiveSource>, output: File, password: String?, tracker: ByteProgressTracker)
}

/**
 * 아카이브에 담을 항목 하나. 폴더인지 파일인지와 파일 크기는 항목을 모을 때 정하며, 구현체는 원본을 다시 확인하지 않고 이 값을 따른다 —
 * 진행 합계를 센 값과 쓰는 값이 같도록.
 */
sealed interface ArchiveSource {

    /** 폴더도 끝에 '/'를 붙이지 않는다 — 폴더 표기는 형식마다 다르므로 구현체가 정한다. */
    val name: String

    /**
     * 폴더 항목. 내용 없이 이름만 담아, 빈 폴더도 압축 해제 시 복원된다.
     * @param name 아카이브 안의 '/' 구분 경로
     */
    data class Folder(override val name: String) : ArchiveSource

    data class Regular(override val name: String, val file: File, val bytes: Long) : ArchiveSource
}
