package com.todokanai.composepracticenew.model

/** @param id 알림 Intent extra로 직렬화되는 식별자. 항목마다 다르다 */
enum class FileOperationType(val id: Int, val isRemote: Boolean) {
    COPY(20, false),
    MOVE(21, false),
    DELETE(22, false),
    REMOTE_DELETE(27, true),
    COMPRESS(23, false),
    UNZIP(24, false),
    /** 압축 파일 내용 보기에서 고른 항목만 로컬 폴더로 푸는 복사. */
    ARCHIVE_COPY(28, false),
    /** 로컬 파일·폴더를 기존 ZIP 압축 파일 안의 폴더에 넣는 추가. */
    ARCHIVE_ADD(29, false),
    ARCHIVE_RENAME(30, false),
    ARCHIVE_DELETE(31, false),
    ARCHIVE_MOVE(32, false),
    DOWNLOAD(25, true),
    UPLOAD(26, true);

    companion object {
        fun fromId(id: Int): FileOperationType? = entries.firstOrNull { it.id == id }
    }
}
