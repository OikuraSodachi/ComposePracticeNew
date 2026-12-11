package com.todokanai.fileexplorer

fun defaultDisplayName(path: String): String = path.substringAfterLast('/').ifEmpty { path }
