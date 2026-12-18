package com.todokanai.composepracticenew.compose

import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.todokanai.composepracticenew.R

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
