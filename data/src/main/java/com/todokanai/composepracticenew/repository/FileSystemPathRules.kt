package com.todokanai.composepracticenew.repository

class FileSystemPathRules(fileSystems: Set<PathRuleFileSystem>) : StoragePathRules {

    private val router = FileSystemRouter(fileSystems)

    // 처리할 파일 시스템이 없는 경로는 배선 오류라 라우터가 실패시킨다 — "부모 없음"이나 경로 그대로의 이름으로 덮지 않도록
    override fun getParentPath(path: String): String? = router.resolve(path).getParent(path)
    override fun displayNameOf(path: String): String = router.resolve(path).displayName(path)
}
