package com.todokanai.composepracticenew.datasource

import java.io.File

/**
 * 루트의 정규 경로는 만들 때 한 번만 구한다 — Android는 정규화 결과를 캐시하지 않으므로 항목마다 구하면 매번 파일시스템을 다시 조회한다.
 */
class ExtractionRoot(root: File) {

    /** [targetOf] 결과의 상위를 이 값까지 따라 올라가는 쪽([ArchiveEntryWriter])이 있어, 결과와 같은 정규화 기준으로 둔다. */
    val directory: File = root.canonicalFile

    private val childPrefix: String = directory.path.let { if (it.endsWith(File.separator)) it else it + File.separator }

    /** 판정에 쓴 경로를 그대로 돌려주므로, 추출은 검증한 바로 그 경로에 쓴다. `.`·`..`는 글자로만 정리하고 링크는 풀지 않는다(#338). 풀 수 있는지는 [extractionSegmentsOf]가 루트와 무관하게 정한다 — 루트를 모르는 내용 보기도 같은 판정을 하도록. */
    fun targetOf(entryName: String): File? {
        val segments = extractionSegmentsOf(entryName) ?: return null
        return directory.resolve(segments.joinToString("/")).normalize().takeIf { it.path.startsWith(childPrefix) }
    }
}

/** 항목 경로만 보고 풀 폴더는 보지 않는다 — 풀 폴더에 붙여 정리하면 루트 위로 올라갔다 다시 들어오는 경로(`../<풀 폴더 이름>/x`)가 풀 폴더 이름에 따라 풀리거나 건너뛰어, 풀 폴더를 모르는 내용 보기와 판정이 어긋난다. */
internal fun extractionSegmentsOf(path: String): List<String>? = path.split('/').let { tokens -> segmentTokenIndicesOf(tokens)?.map(tokens::get) }

internal fun segmentTokenIndicesOf(tokens: List<String>): List<Int>? {
    if (tokens.size > 1 && tokens.first().isEmpty()) return null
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
