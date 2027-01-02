package com.todokanai.composepracticenew.compose.holder

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SelectableFileRow(
    modifier: Modifier,
    isSelected: Boolean,
    clickEnabled: Boolean,
    onClick: () -> Unit,
    amount: String?,
    iconAndName: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .clickable(enabled = clickEnabled, onClick = onClick)
            .background(if (isSelected) Color.LightGray else Color.Transparent)
            .fillMaxWidth()
            .height(60.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        iconAndName()

        Text(
            text = amount.orEmpty(),
            fontSize = 15.sp,
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.Bottom)
                .padding(4.dp)
        )
    }
}

@Composable
fun FileRowSubtitle(text: String?) {
    Text(
        text = text.orEmpty(),
        fontSize = 15.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp, end = 4.dp)
    )
}
