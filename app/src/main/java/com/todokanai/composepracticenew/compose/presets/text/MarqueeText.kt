package com.todokanai.composepracticenew.compose.presets.text

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.basicMarquee
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val END_FADE_WIDTH = 24.dp

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified
) {
    var contentWidth by remember { mutableStateOf(0) }
    Text(
        text = text,
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                if (isOverflowing(contentWidth)) drawEndFade()
            }
            .basicMarquee(iterations = Int.MAX_VALUE),
        style = style,
        color = color,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { contentWidth = it.size.width }
    )
}

private fun DrawScope.isOverflowing(contentWidth: Int): Boolean = contentWidth > size.width

private fun DrawScope.drawEndFade() {
    val fadeWidth = END_FADE_WIDTH.toPx().coerceAtMost(size.width)
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val fadeStartX = if (isRtl) fadeWidth else size.width - fadeWidth
    val fadeEndX = if (isRtl) 0f else size.width
    drawRect(
        brush = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = fadeStartX, endX = fadeEndX),
        topLeft = Offset(if (isRtl) 0f else fadeStartX, 0f),
        size = Size(fadeWidth, size.height),
        blendMode = BlendMode.DstIn
    )
}
