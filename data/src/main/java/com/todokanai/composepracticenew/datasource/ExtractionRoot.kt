package com.todokanai.composepracticenew.datasource

import java.io.File

class ExtractionRoot(root: File) {

    val directory: File = root.canonicalFile

    private val childPrefix: String = directory.path.let { if (it.endsWith(File.separator)) it else it + File.separator }

    fun targetOf(entryName: String): File? {
        val segments = extractionSegmentsOf(entryName) ?: return null
        return directory.resolve(segments.joinToString("/")).normalize().takeIf { it.path.startsWith(childPrefix) }
    }
}

private const val NUL = '\u0000'

internal fun extractionSegmentsOf(path: String): List<String>? = path.split('/').let { tokens -> segmentTokenIndicesOf(tokens)?.map(tokens::get) }

internal fun segmentTokenIndicesOf(tokens: List<String>): List<Int>? {
    if (tokens.size > 1 && tokens.first().isEmpty()) return null
    if (tokens.any { NUL in it }) return null
    val kept = ArrayDeque<Int>()
    tokens.forEachIndexed { index, token ->
        when (token) {
            "", "." -> Unit
            ".." -> kept.removeLastOrNull() ?: return null
            else -> kept.addLast(index)
        }
    }
    return kept.toList().ifEmpty { null }
}
