package com.todokanai.composepracticenew.repository

class FileSystemNameMatching(fileSystems: Set<NameMatchFileSystem>) : StorageNameMatching {

    private val router = FileSystemRouter(fileSystems)

    override fun matchKeyOf(name: String, location: String): String =
        router.resolve(location).nameMatchKeyOf(name, location)
}
