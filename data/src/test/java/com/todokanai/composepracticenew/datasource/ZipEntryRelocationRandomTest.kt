package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.FailureReason
import com.todokanai.composepracticenew.model.IoResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ZipEntryRelocationRandomTest {

    @Test
    fun `같은 경로의 항목이 없는 ZIP에서 항목을 옮기면 무엇을 답해도 겹치는 자리가 없고 잃는 항목이 없다`() {
        val random = Random(645)
        val outcomes = HashMap<Outcome, Int>()
        repeat(ATTEMPTS) { attempt ->
            val scene = randomSceneOf(random, withLinks = attempt % 2 == 0) ?: return@repeat
            outcomes.merge(checkedOutcomeOf(scene, RandomAnswers(random)), 1, Int::plus)
        }

        assertEquals("모든 결말이 나와야 검사가 뜻이 있다: $outcomes", Outcome.entries.toSet(), outcomes.keys)
    }

    private enum class Outcome { NOT_ASKED, REPLACED, SKIPPED, LINK_FAILED }

    private class Scene(
        val places: List<List<String>>,
        val infos: List<ArchiveEntryInfo>,
        val selected: Set<Int>,
        val newPlaces: Map<Int, List<String>>,
        val destination: List<String>,
    ) {
        val unselected = places.indices.filter { it !in selected }

        override fun toString() = "${infos.map { "${it.path}(${it.kind})" }} 고름 $selected → ${destination.joinToString("/")}/"
    }

    private class RandomAnswers(private val random: Random) : ZipOverlapResolver {
        val proceeded = mutableListOf<List<String>>()
        val skipped = mutableListOf<List<String>>()

        override suspend fun fileOverlapChoice(placeFromRoot: List<String>): ConflictChoice =
            if (random.nextBoolean()) ConflictChoice.PROCEED.also { proceeded += placeFromRoot }
            else ConflictChoice.SKIP.also { skipped += placeFromRoot }

        override suspend fun kindMismatchChoice(placeFromRoot: List<String>): KindMismatchChoice =
            KindMismatchChoice.SKIP.also { skipped += placeFromRoot }
    }

    private fun randomSceneOf(random: Random, withLinks: Boolean): Scene? {
        val kinds = LinkedHashMap<List<String>, ArchiveEntryKind>()
        val parents = mutableListOf(emptyList<String>())
        repeat(random.nextInt(2, 9)) {
            val place = parents.random(random) + "abc"[random.nextInt(3)].toString()
            if (place.size <= MAX_DEPTH && place !in kinds) {
                kinds[place] = randomKindOf(random, withLinks)
                if (kinds[place] == ArchiveEntryKind.FOLDER) parents += place
            }
        }
        val source = parents.random(random)
        val destination = parents.random(random)
        val picked = kinds.keys.filter { it.size == source.size + 1 && it.startsWith(source) && random.nextInt(3) > 0 }
        if (picked.isEmpty() || destination == source || picked.any { destination.startsWith(it) }) return null

        val listed = kinds.entries.filter { (place, kind) -> !isImpliedFolder(place, kind, kinds.keys) || random.nextBoolean() }.shuffled(random)
        val places = listed.map { it.key }
        val selected = places.indices.filter { i -> picked.any { places[i].startsWith(it) } }.toSet()
        return Scene(
            places = places,
            infos = listed.map { (place, kind) -> entryInfo(pathOf(place, kind), kind) },
            selected = selected,
            newPlaces = selected.associateWith { destination + places[it].drop(source.size) },
            destination = destination,
        )
    }

    private fun randomKindOf(random: Random, withLinks: Boolean): ArchiveEntryKind = when (random.nextInt(if (withLinks) 6 else 5)) {
        0, 1, 2 -> ArchiveEntryKind.FOLDER
        5 -> ArchiveEntryKind.LINK
        else -> ArchiveEntryKind.FILE
    }

    private fun isImpliedFolder(place: List<String>, kind: ArchiveEntryKind, all: Set<List<String>>): Boolean =
        kind == ArchiveEntryKind.FOLDER && all.any { it != place && it.startsWith(place) }

    private fun pathOf(place: List<String>, kind: ArchiveEntryKind): String =
        place.joinToString("/") + if (kind == ArchiveEntryKind.FOLDER) "/" else ""

    private fun checkedOutcomeOf(scene: Scene, answers: RandomAnswers): Outcome {
        val entries = scene.infos.map { info -> ZipRenameEntry(info, isUtf8Name = true) }
        val destinations = scene.newPlaces.entries.associate { (i, place) -> scene.places[i] to ZipEntryDestination(place, pathOf(place, scene.infos[i].kind)) }
        val relocation = ZipRelocation(
            entries = zipRelocationEntriesOf(entries, scene.selected) { destinations.getValue(it.segments) },
            targetFolderDepth = scene.destination.size,
            addedText = "",
        )
        val result = runBlocking { zipRelocationPlanOf(relocation, answers) }

        val staying = scene.selected.filterTo(HashSet()) { i -> answers.skipped.any { scene.newPlaces.getValue(i).startsWith(it) } }
        val remaining = scene.unselected + staying
        val asked = answers.proceeded + answers.skipped
        assertTrue("빈 자리를 물었다: $scene $asked", asked.all { place -> remaining.any { scene.places[it].startsWith(place) } })
        if (result !is IoResult.Success) {
            assertTrue("링크가 아닌 실패: $scene $result", (result as? IoResult.ItemFailed)?.reason is FailureReason.UnsupportedLink)
            assertTrue("겹치지 않는 링크로 실패: $scene", hasLinkUnderSharedTop(scene, scene.selected - staying, remaining))
            return Outcome.LINK_FAILED
        }
        assertTrue("합치는 폴더로 링크를 옮겼다: $scene", (scene.selected - staying).none { isLinkMovedUnderRemainingTop(scene, it, remaining) })
        checkEdits(scene, result.value.edits, staying, answers)
        return when {
            staying.isNotEmpty() -> Outcome.SKIPPED
            asked.isNotEmpty() -> Outcome.REPLACED
            else -> Outcome.NOT_ASKED
        }
    }

    private fun isLinkMovedUnderRemainingTop(scene: Scene, moving: Int, remaining: List<Int>): Boolean {
        val newTop = scene.newPlaces.getValue(moving).take(scene.destination.size + 1)
        return scene.infos[moving].kind == ArchiveEntryKind.LINK && remaining.any { scene.places[it].startsWith(newTop) }
    }

    private fun hasLinkUnderSharedTop(scene: Scene, moving: Set<Int>, remaining: List<Int>): Boolean {
        val topSize = scene.destination.size + 1
        val movingTops = moving.map { scene.newPlaces.getValue(it).take(topSize) to scene.infos[it].kind }
        val remainingTops = remaining.filter { scene.places[it].size >= topSize }.map { scene.places[it].take(topSize) to scene.infos[it].kind }
        val shared = movingTops.map { it.first }.toSet() intersect remainingTops.map { it.first }.toSet()
        return (movingTops + remainingTops).any { (top, kind) -> kind == ArchiveEntryKind.LINK && top in shared }
    }

    private fun checkEdits(scene: Scene, edits: List<ZipEntryEdit>, staying: Set<Int>, answers: RandomAnswers) {
        val detail by lazy { "$scene 덮음 ${answers.proceeded} 건너뜀 ${answers.skipped} 결과 $edits" }
        val final = edits.indices.filter { edits[it] != ZipEntryEdit.Remove }
            .associateWith { if (edits[it] is ZipEntryEdit.Rename) scene.newPlaces.getValue(it) else scene.places[it] }
        val finalPlaces = final.values.toSet()
        val finalFolders = final.filterKeys { scene.infos[it].isFolder }.values.toSet()
        fun verify(problem: String, holds: Boolean) {
            if (!holds) throw AssertionError("$problem: $detail")
        }

        verify("같은 경로가 둘이다", final.size == finalPlaces.size)
        verify(
            "파일 아래에 항목이 있다",
            final.none { (i, place) -> !scene.infos[i].isFolder && finalPlaces.any { it != place && it.startsWith(place) } },
        )
        edits.forEachIndexed { i, edit ->
            if (i in staying || i !in scene.selected) {
                verify("남아야 할 항목을 옮겼다", edit !is ZipEntryEdit.Rename)
                verify("남아야 할 항목을 지웠다", edit != ZipEntryEdit.Remove || (scene.places[i] in answers.proceeded && scene.places[i] in finalPlaces))
            } else if (!scene.infos[i].isFolder) {
                verify("옮길 항목을 옮기지 않았다", edit is ZipEntryEdit.Rename)
            } else if (staying.any { scene.places[it].startsWith(scene.places[i]) }) {
                verify("남은 항목 위의 폴더 항목을 원래 자리에 두지 않았다", edit == ZipEntryEdit.Keep)
            } else {
                verify("폴더 항목을 옮기지 않았다", edit != ZipEntryEdit.Keep)
                verify("폴더 항목을 잃었다", edit != ZipEntryEdit.Remove || scene.newPlaces.getValue(i) in finalFolders)
            }
        }
    }

    private companion object {
        const val ATTEMPTS = 400_000
        const val MAX_DEPTH = 4
    }
}
