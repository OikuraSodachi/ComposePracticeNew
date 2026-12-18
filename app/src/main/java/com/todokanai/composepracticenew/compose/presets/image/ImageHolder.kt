package com.todokanai.composepracticenew.compose.presets.image

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.todokanai.composepracticenew.myobjects.AppConstants
import com.todokanai.composepracticenew.ui.thumbnail.Thumbnail

@Composable
fun ImageHolder(
    modifier: Modifier,
    icon: Painter,
    data: Thumbnail?
) {
    if (data != null) {
        val context = LocalContext.current
        val sizePx = with(LocalDensity.current) { AppConstants.THUMBNAIL_SIZE_DP.roundToPx() }
        val imageRequest = remember(data, sizePx) {
            ImageRequest.Builder(context)
                .data(data)
                .size(sizePx, sizePx)
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            modifier = modifier,
            placeholder = icon,
            error = icon
        )
    } else {
        Image(
            painter = icon,
            contentDescription = null,
            modifier = modifier
        )
    }
}
