package com.todokanai.composepracticenew.compose.holder

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.ui.model.FileType
import com.todokanai.composepracticenew.ui.model.SearchResult

@Composable
fun SearchResultHolder(
    modifier: Modifier,
    result: SearchResult,
    typeIcons: Map<FileType, Painter>,
    onClick: () -> Unit,
    onOpenLocation: (location: String) -> Unit
) {
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .fillMaxWidth()
            .height(60.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileIconAndName(item = result.item, typeIcons = typeIcons) {
            Text(
                text = result.location.orEmpty(),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp, end = 4.dp)
            )
        }

        result.location?.let { location ->
            TextButton(onClick = { onOpenLocation(location) }) {
                Text(text = stringResource(R.string.btn_open_location))
            }
        }
    }
}
