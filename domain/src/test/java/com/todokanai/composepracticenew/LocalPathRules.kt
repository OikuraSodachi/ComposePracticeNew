package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.repository.StoragePathRules

internal class LocalPathRules : StoragePathRules {
    override fun getParentPath(path: String): String? = path.substringBeforeLast('/').takeIf { it.isNotEmpty() && it != path }
    override fun displayNameOf(path: String): String = path.substringAfterLast('/').ifEmpty { path }
}
