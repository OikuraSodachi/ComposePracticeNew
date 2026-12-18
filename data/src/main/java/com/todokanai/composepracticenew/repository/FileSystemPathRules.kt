package com.todokanai.composepracticenew.repository

class FileSystemPathRules(fileSystems: Set<PathRuleFileSystem>) : StoragePathRules {

    private val router = FileSystemRouter(fileSystems)

    override fun getParentPath(path: String): String? = router.resolve(path).getParent(path)
    override fun displayNameOf(path: String): String = router.resolve(path).displayName(path)
}
