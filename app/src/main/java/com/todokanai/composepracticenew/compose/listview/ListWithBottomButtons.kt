package com.todokanai.composepracticenew.compose.listview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * 버튼을 목록 아래에 나란히 두지 않고 겹쳐, 다중 선택으로 들어가 버튼이 나타나도 진행 중인 드래그 선택의 기준(목록 위치·크기)이 바뀌지 않게 한다(#520). 알려진 한계: 드래그의 아래쪽 자동 스크롤 영역 일부는 버튼 뒤에 놓인다.
 * @param content 받은 여백을 목록 안쪽 여백으로 써야 마지막 행을 버튼 위까지 스크롤할 수 있다
 */
@Composable
fun ListWithBottomButtons(
    modifier: Modifier,
    buttons: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    // Scaffold는 bottomBar를 내용 위에 겹쳐 놓고 그 높이를 같은 프레임에 내용의 여백으로 넘긴다. 시스템 영역 여백은 화면 호스트가 이미 처리하므로 더하지 않는다
    Scaffold(
        modifier = modifier,
        bottomBar = {
            // 뒤로 지나가는 행이 비치지 않도록 화면 배경색으로 칠하고, 버튼 사이 빈 곳의 터치가 가려진 행으로 넘어가지 않도록 바 영역에서 받는다
            // (빈 pointerInput은 맞힌 것으로 처리돼 아래 형제로 넘기지 않는다 — Material Surface와 같은 방식). 이미 진행 중인 드래그는 손가락을 댈 때 대상이 정해져 영향받지 않는다
            Box(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) {}
            ) { buttons() }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        content = content
    )
}
