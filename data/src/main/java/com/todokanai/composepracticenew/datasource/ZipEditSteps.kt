package com.todokanai.composepracticenew.datasource

/** 사본에 차례로 실행할 zip4j의 이름 기준 고치기 하나. */
internal sealed interface ZipEditStep {

    /**
     * zip4j `removeFiles`. 이름이 정확히 같은 항목을 모두 지우고, '/'로 끝나는 이름은 그 이름으로 시작하는 항목도 모두 지운다. 지금 있는 항목의 이름이 아닌 키는 쓰지 않는다.
     * @param names 지울 항목의 지금 이름
     */
    data class Remove(val names: List<String>) : ZipEditStep

    /**
     * zip4j `renameFiles`. 키로 시작하는 항목마다 키 자리를 값으로 바꾼다(어느 키를 고를지는 정해지지 않는다). 키가 폴더 항목인데 값이 '/'로 끝나지 않으면 값에 '/'를 붙인다. 지금 있는 항목의 이름이 아닌 키는 쓰지 않는다.
     * @param names 지금 이름 → 새 이름
     */
    data class Rename(val names: Map<String, String>) : ZipEditStep
}

/**
 * 사본에 차례로 실행할 zip4j 고치기들.
 * @param steps 실행할 순서의 고치기
 */
internal class ZipEditPlan(val steps: List<ZipEditStep>) {
    /** 바꿀 것이 없으면 true. */
    val isEmpty: Boolean get() = steps.isEmpty()
}

/**
 * zip4j 규칙으로 [steps]를 [infos]에 차례로 실행한 결과를 구한다.
 * @param steps 실행할 고치기
 * @param infos 항목별 목록 정보
 * @return 항목 번호별 결과 이름(지워졌으면 null). 이름 바꾸기에서 한 항목이 결과가 다른 둘 이상의 키로 시작하면(zip4j가 어느 쪽을 고를지 정해지지 않는다) null
 */
internal fun isolatedResultOf(steps: List<ZipEditStep>, infos: List<ArchiveEntryInfo>): List<String?>? {
    val names = infos.mapTo(ArrayList<String?>()) { it.path }
    for (step in steps) {
        when (step) {
            is ZipEditStep.Remove -> {
                val keys = step.names.filter { zip4jHeaderOf(it, names) != null }
                names.indices.forEach { i ->
                    val name = names[i] ?: return@forEach
                    if (keys.any { name == it || (it.endsWith('/') && name.startsWith(it)) }) names[i] = null
                }
            }
            is ZipEditStep.Rename -> {
                val keys = step.names.mapNotNull { (from, to) ->
                    val header = zip4jHeaderOf(from, names) ?: return@mapNotNull null
                    from to if (infos[header].isFolder && !to.endsWith('/')) "$to/" else to
                }
                val renamed = names.map { name ->
                    name ?: return@map null
                    val results = keys.filter { (from, _) -> name.startsWith(from) }.mapTo(HashSet()) { (from, to) -> to + name.substring(from.length) }
                    if (results.size > 1) return null
                    results.singleOrNull() ?: name
                }
                names.clear()
                names += renamed
            }
        }
    }
    return names
}

/**
 * zip4j가 고치기의 키 [key]를 지금 있는 항목으로 받아들일 때 찾는 항목 번호를 구한다 — 이름이 같은 항목, 없으면 '\\'를 '/'로, 그래도 없으면 '/'를 '\\'로 바꾼 이름과 같은 항목.
 * @param key 고치기의 키
 * @param names 항목 번호별 지금 이름(지워졌으면 null)
 * @return 찾은 항목 번호. 없으면 null(zip4j는 그 키를 쓰지 않는다)
 */
private fun zip4jHeaderOf(key: String, names: List<String?>): Int? =
    sequenceOf(key, key.replace('\\', '/'), key.replace('/', '\\')).firstNotNullOfOrNull { candidate -> names.indexOf(candidate).takeIf { it >= 0 } }

/** 폴더 항목이면 true. */
internal val ArchiveEntryInfo.isFolder: Boolean get() = kind == ArchiveEntryKind.FOLDER
