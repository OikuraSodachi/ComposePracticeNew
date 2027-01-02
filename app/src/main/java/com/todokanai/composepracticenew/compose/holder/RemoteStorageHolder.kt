package com.todokanai.composepracticenew.compose.holder

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.todokanai.composepracticenew.ui.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.ui.model.RemoteStorageItem

@Composable
fun RemoteStorageHolder(
    modifier: Modifier = Modifier,
    item: RemoteStorageItem,
    enabled: Boolean = true,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = modifier
            .clickable(enabled = enabled, onClick = onClick)
            .fillMaxWidth()
            .height(70.dp)
            .padding(start = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
            Text(
                text = item.address,
                fontSize = 13.sp
            )
        }
        IconButton(onClick = onEdit, enabled = enabled) {
            Icon(imageVector = Icons.Default.Edit, contentDescription = "수정")
        }
        IconButton(onClick = onDelete, enabled = enabled) {
            Icon(imageVector = Icons.Default.Delete, contentDescription = "삭제")
        }
    }
}

@Preview
@Composable
private fun RemoteStorageHolderPreview() {
    RemoteStorageHolder(
        item = RemoteStorageItem(
            id = 1,
            name = "내 NAS",
            address = "192.168.0.1",
            port = 21,
            userId = "user",
            password = "",
            settings = RemoteProtocolSettings.Ftp("UTF-8")
        ),
        onClick = {},
        onEdit = {},
        onDelete = {}
    )
}
