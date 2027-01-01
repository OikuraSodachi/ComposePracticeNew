package com.todokanai.composepracticenew.model

enum class FileOperationType(val isRemote: Boolean) {
    COPY(false),
    MOVE(false),
    DELETE(false),
    REMOTE_DELETE(true),
    COMPRESS(false),
    UNZIP(false),
    /** 압축 파일 내용 보기에서 고른 항목만 로컬 폴더로 푸는 복사. */
    ARCHIVE_COPY(false),
    /** 로컬 파일·폴더를 기존 ZIP 압축 파일 안의 폴더에 넣는 추가. */
    ARCHIVE_ADD(false),
    ARCHIVE_RENAME(false),
    ARCHIVE_DELETE(false),
    ARCHIVE_MOVE(false),
    DOWNLOAD(true),
    UPLOAD(true)
}
