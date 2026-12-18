package com.todokanai.composepracticenew.datasource

internal sealed interface ZipEditStep {

    data class Remove(val names: List<String>) : ZipEditStep

    data class Rename(val names: Map<String, String>) : ZipEditStep
}

internal class ZipEditPlan(val steps: List<ZipEditStep>) {
    val isEmpty: Boolean get() = steps.isEmpty()
}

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

private fun zip4jHeaderOf(key: String, names: List<String?>): Int? =
    sequenceOf(key, key.replace('\\', '/'), key.replace('/', '\\')).firstNotNullOfOrNull { candidate -> names.indexOf(candidate).takeIf { it >= 0 } }

internal val ArchiveEntryInfo.isFolder: Boolean get() = kind == ArchiveEntryKind.FOLDER
