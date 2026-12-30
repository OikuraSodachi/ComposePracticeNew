package com.todokanai.composepracticenew.compose.listview

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class FolderScrollStateTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var shown by mutableStateOf<Folder?>(Folder("/a", ROWS))
    private var screenHeight by mutableIntStateOf(800)
    private var isListDrawn by mutableStateOf(true)
    private lateinit var listState: LazyListState

    @Test
    fun `하위 폴더에서 나오면 들어가기 전과 같은 화면으로 돌아간다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30, 12)

        open("/a/row33")
        assertEquals("row0" to 0, topRow())
        open("/a")

        assertEquals("row30" to 12, topRow())
    }

    @Test
    fun `일부가 위로 가려진 폴더에 들어갔다 나와도 같은 화면으로 돌아간다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30, 12)

        open("/a/row30")
        open("/a")

        assertEquals("row30" to 12, topRow())
    }

    @Test
    fun `순서가 바뀌고 항목이 늘어도 들어갔던 폴더가 같은 높이에 보인다`() {
        composeRule.setContent { FolderList() }
        scrollTo(20)
        val before = topOf("row23")
        open("/a/row23")

        open("/a", listOf("new1", "new2") + ROWS.reversed())

        assertEquals(before, topOf("row23"))
    }

    @Test
    fun `맨 위에 있던 항목이 없어져도 들어갔던 폴더가 같은 높이에 보인다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30)
        val before = topOf("row33")
        open("/a/row33")

        open("/a", ROWS - "row30")

        assertEquals(before, topOf("row33"))
    }

    @Test
    fun `들어갔던 폴더가 없어졌으면 맨 위에서 시작한다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30)
        open("/a/row33")

        open("/a", ROWS - "row33")

        assertEquals("row0" to 0, topRow())
    }

    @Test
    fun `여러 단계를 한 번에 나오면 그쪽으로 들어갔던 폴더의 위치로 돌아간다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30)
        open("/a/row33")
        scrollTo(20)
        open("/a/row33/row21")

        open("/a")

        assertEquals("row30" to 0, topRow())
    }

    @Test
    fun `나왔던 폴더에 다시 들어가면 맨 위에서 시작한다`() {
        composeRule.setContent { FolderList() }
        open("/a/row3")
        scrollTo(20)
        open("/a")

        open("/a/row3")

        assertEquals("row0" to 0, topRow())
    }

    @Test
    fun `보이지 않던 폴더로 건너뛰어 들어갔다 나오면 그 폴더가 맨 위쪽에 보인다`() {
        composeRule.setContent { FolderList() }

        open("/a/row40/row1")
        open("/a")

        assertEquals("row40" to 0, topRow())
    }

    @Test
    fun `다른 가지로 옮겼다가 나오면 나온 쪽의 폴더가 맨 위쪽에 보인다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30)
        open("/a/row33")
        open("/a/row10")

        open("/a")

        assertEquals("row10" to 0, topRow())
    }

    @Test
    fun `하위 폴더가 비어 있거나 열리지 않아도 상위 폴더의 위치로 돌아간다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30)

        open("/a/row33", emptyList())
        open("/a")
        assertEquals("row30" to 0, topRow())
        show(null)
        open("/a")
        assertEquals("row30" to 0, topRow())
    }

    @Test
    fun `조회 중 표시 없이 바로 바뀌는 목록도 들어갔던 폴더의 위치로 돌아간다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30, 12)

        show(Folder("/a/row33", ROWS))
        assertEquals("row0" to 0, topRow())
        show(Folder("/a", ROWS))

        assertEquals("row30" to 12, topRow())
    }

    @Test
    fun `화면 상태를 저장했다 복원해도 지금 폴더와 상위 폴더의 위치가 남는다`() {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { FolderList() }
        scrollTo(30, 12)
        open("/a/row33")
        scrollTo(20, 7)

        restoration.emulateSavedInstanceStateRestore()

        assertEquals("row20" to 7, topRow())
        open("/a")
        assertEquals("row30" to 12, topRow())
    }

    @Test
    fun `복원하는 사이 맨 위 항목이 없어졌으면 맨 위에서 시작한다`() {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { FolderList() }
        scrollTo(30)
        restoration.emulateSavedInstanceStateRestore()
        assertEquals("row30" to 0, topRow())

        open("/a/row33")
        restoration.emulateSavedInstanceStateRestore()
        open("/a", ROWS - "row33")

        assertEquals("row0" to 0, topRow())
    }

    @Test
    fun `하위 폴더에 있는 동안 화면 높이가 바뀌면 들어갔던 폴더가 맨 위쪽에 보인다`() {
        composeRule.setContent { FolderList() }
        scrollTo(30)
        open("/a/row36")
        composeRule.runOnIdle { screenHeight = 300 }

        open("/a")

        assertEquals("row36" to 0, topRow())
    }

    @Test
    fun `목록을 그리지 않은 채 저장과 복원을 되풀이해도 위치가 남는다`() {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { FolderList() }
        scrollTo(30, 12)
        drawList(false)

        restoration.emulateSavedInstanceStateRestore()
        restoration.emulateSavedInstanceStateRestore()
        drawList(true)

        assertEquals("row30" to 12, topRow())
    }

    @Test
    fun `상위 폴더로 나온 뒤 목록을 그리기 전에 저장했다 복원하면 들어갔던 폴더가 맨 위쪽에 보인다`() {
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent { FolderList() }
        scrollTo(30)
        open("/a/row33")
        drawList(false)
        open("/a")

        restoration.emulateSavedInstanceStateRestore()
        drawList(true)

        assertEquals("row33" to 0, topRow())
    }

    @Test
    fun `확정하지 않은 폴더 이동은 보이던 폴더와 들어갔던 위치를 바꾸지 않는다`() {
        val states = FolderScrollStates<String>()
        fun transitionTo(path: String) = states.transitionTo(path, folderRowsOf(ROWS), 800, ::parentOf)
        val parent = transitionTo("/a")
        assertNull(states.shownState())
        parent.commit()
        composeRule.setContent { RowList(parent.state, ROWS) }
        composeRule.runOnIdle { runBlocking { parent.state.scrollToItem(30, 12) } }
        val enteredTop = composeRule.runOnIdle { parent.state.layoutInfo.visibleItemsInfo.single { it.key == "row33" }.offset }
        val child = transitionTo("/a/row33")
        child.commit()

        transitionTo("/b")

        assertSame(child.state, states.shownState())
        val returned = transitionTo("/a").state
        assertEquals(33 to -enteredTop, returned.firstVisibleItemIndex to returned.firstVisibleItemScrollOffset)
    }

    @Composable
    private fun FolderList() {
        val folder = shown
        val rows = folder?.rows.orEmpty()
        listState = rememberFolderScrollState(
            shownFolder = folder?.path,
            rows = folderRowsOf(rows),
            parentOf = ::parentOf,
            screenHeight = screenHeight
        )
        if (rows.isEmpty() || !isListDrawn) return
        RowList(listState, rows)
    }

    @Composable
    private fun RowList(state: LazyListState, rows: List<String>) {
        LazyColumn(state = state, modifier = Modifier.height(400.dp)) {
            items(rows, key = { it }) { Box(Modifier.fillMaxWidth().height(50.dp)) }
        }
    }

    private fun folderRowsOf(rows: List<String>) =
        FolderRows<String, String>(rows, listKeyOf = { it }, folderListKeyOf = { it.substringAfterLast('/') }, identityOf = { it })

    private fun parentOf(path: String): String? = path.substringBeforeLast('/').ifEmpty { null }

    private fun open(path: String, rows: List<String> = ROWS) {
        show(null)
        show(Folder(path, rows))
    }

    private fun show(folder: Folder?) {
        composeRule.runOnIdle { shown = folder }
        composeRule.waitForIdle()
    }

    private fun drawList(drawn: Boolean) {
        composeRule.runOnIdle { isListDrawn = drawn }
        composeRule.waitForIdle()
    }

    private fun scrollTo(index: Int, offset: Int = 0) {
        composeRule.runOnIdle { runBlocking { listState.scrollToItem(index, offset) } }
        assertEquals("row$index" to offset, topRow())
    }

    private fun topRow(): Pair<String?, Int> = composeRule.runOnIdle {
        shown?.rows?.getOrNull(listState.firstVisibleItemIndex) to listState.firstVisibleItemScrollOffset
    }

    private fun topOf(row: String): Int = composeRule.runOnIdle {
        listState.layoutInfo.visibleItemsInfo.single { it.key == row }.offset
    }

    private data class Folder(val path: String, val rows: List<String>)

    private companion object {
        val ROWS = List(60) { "row$it" }
    }
}
