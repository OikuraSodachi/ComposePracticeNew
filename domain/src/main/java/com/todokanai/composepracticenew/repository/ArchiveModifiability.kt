package com.todokanai.composepracticenew.repository

/**
 * 압축 파일을 바꾸는 작업(항목 추가 [ArchiveAddRepository], 항목 고치기 [ArchiveEditRepository])을 받을 수 있는 형식인지 판정한다.
 * 화면이 추가·고치기 메뉴를 보일지 정하는 데 쓴다. 두 작업은 같은 형식만 받는다.
 */
fun interface ArchiveModifiability {
    /**
     * [archivePath]의 압축 파일이 항목을 추가하거나 고칠 수 있는 형식인지 이름으로 판정한다. 이름으로 알 수 없는 제약(이름이 같은 분할 압축)은 실행할 때 거부한다.
     * @param archivePath 압축 파일 경로
     * @return 바꿀 수 있는 형식의 이름이면 true
     */
    fun canModify(archivePath: String): Boolean
}
