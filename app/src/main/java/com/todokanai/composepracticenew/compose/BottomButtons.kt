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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
        if (moreActions.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .wrapContentSize()
            ) {
                var expanded by remember { mutableStateOf(false) }
                TextButton(
                    modifier = Modifier,
                    onClick = { expanded = !expanded }
                ) {
                    Text(strMore)
                    MyDropdownMenu(
                        contents = dropdownContents,
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    )
                }
            }
        }
    }
}