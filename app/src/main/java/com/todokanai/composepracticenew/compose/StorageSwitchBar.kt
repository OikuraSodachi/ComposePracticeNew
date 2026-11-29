package com.todokanai.composepracticenew.compose

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.todokanai.composepracticenew.R

/**
 * 로컬/원격 스토리지 뷰를 전환하는 탭 바. isRemote가 true이면 원격 탭이 선택된 상태로 표시된다.
 * @param remoteVisible 원격 탭을 보일지. false면 원격 탭을 그리지 않고 그 자리를 비워 둔다 — 로컬 탭의 크기·위치가 바뀌지 않도록(연결된 원격 세션이 없을 때, #523·#559)
 */
@Composable
fun StorageSwitchBar(
    modifier: Modifier = Modifier,
    isRemote: Boolean,
    remoteVisible: Boolean,
    onSwitchToLocal: () -> Unit,
    onSwitchToRemote: () -> Unit
) {
    TabRow(
        modifier = modifier,
        selectedTabIndex = if (isRemote) 1 else 0
    ) {
        Tab(
            selected = !isRemote,
            onClick = onSwitchToLocal,
            text = { Text(stringResource(R.string.tab_local)) }
        )
        // 원격 탭이 없을 때도 빈 칸을 두 번째 자식으로 둔다 — TabRow는 자식 수로 폭을 나누므로
        if (remoteVisible) {
            Tab(
                selected = isRemote,
                onClick = onSwitchToRemote,
                text = { Text(stringResource(R.string.tab_remote)) }
            )
        } else {
            Spacer(Modifier)
        }
    }
}
