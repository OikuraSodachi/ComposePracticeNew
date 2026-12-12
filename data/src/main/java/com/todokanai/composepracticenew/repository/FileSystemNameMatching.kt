package com.todokanai.composepracticenew.repository

class FileSystemNameMatching(fileSystems: Set<NameMatchFileSystem>) : StorageNameMatching {

    private val router = FileSystemRouter(fileSystems)

    // 충돌 판정은 탐색이 조회한 목록의 폴더에서만 물으므로, 처리할 파일 시스템이 없는 위치는 배선 오류다
    override fun matchKeyOf(name: String, location: String): String =
        router.resolve(location).nameMatchKeyOf(name, location)
}
