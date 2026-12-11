package com.todokanai.composepracticenew.compose.presets.dropdownmenu

import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

data class DropdownItem(val label: String, val onClick: () -> Unit)

@Composable
fun MyDropdownMenu(
    contents: List<DropdownItem>,
    expanded : MutableState<Boolean>
) {
    DropdownMenu(
        modifier = Modifier.wrapContentSize(),
        expanded = expanded.value,
        onDismissRequest = { expanded.value = false }
    ) {
        contents.forEach {
            DropdownMenuItem(
                text = { Text(it.label) },
                onClick = it.onClick
            )
        }
    }
}

@Preview
@Composable
private fun DropdownMenuPreview(){
    MyDropdownMenu(
        contents = listOf(DropdownItem("1") {}, DropdownItem("2") {}, DropdownItem("3") {}),
        expanded = remember {mutableStateOf(true)}
    )
}

