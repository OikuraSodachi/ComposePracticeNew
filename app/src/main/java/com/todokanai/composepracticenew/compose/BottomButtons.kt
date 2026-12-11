package com.todokanai.composepracticenew.compose

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dropdownmenu.DropdownItem
import com.todokanai.composepracticenew.compose.presets.dropdownmenu.MyDropdownMenu

class BottomButtonAction(@StringRes val labelRes: Int, val onClick: () -> Unit)

@Composable
fun BottomButtons(
    modifier: Modifier,
    primaryActions: List<BottomButtonAction>,
    moreActions: List<BottomButtonAction>,
) {
    val strMore = stringResource(R.string.btn_more)
    // remember 없이 매번 만든다 — 항목 목록은 호출부가 기억해 넘기고, stringResource는 컴포지션 안에서 읽어야 구성 변경(언어 등)을 따른다
    val dropdownContents = moreActions.map { DropdownItem(stringResource(it.labelRes), it.onClick) }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        primaryActions.forEach { action ->
            TextButton(
                onClick = action.onClick,
                Modifier.weight(1f)
            ) {
                Text(stringResource(action.labelRes))
            }
        }
        // 더보기 항목이 없을 때 버튼을 그리면 눌러도 빈 메뉴만 열린다
        if (moreActions.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .wrapContentSize()
            ) {
                val expanded = remember { mutableStateOf(false) }
                TextButton(
                    modifier = Modifier,
                    onClick = { expanded.value = !expanded.value }
                ) {
                    Text(strMore)
                    MyDropdownMenu(
                        contents = dropdownContents,
                        expanded = expanded
                    )
                }
            }
        }
    }
}