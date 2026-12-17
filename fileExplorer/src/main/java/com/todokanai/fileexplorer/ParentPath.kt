package com.todokanai.fileexplorer

/** 마지막 '/' 앞의 경로를 돌려준다. '/'가 없거나 그 앞이 비었으면(`"/"`, `"/a"`) null. */
fun defaultParentPath(path: String): String? =
    path.substringBeforeLast('/').takeIf { it.isNotEmpty() && it != path }
