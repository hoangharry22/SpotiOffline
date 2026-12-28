package com.spotioffline.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * A thin seek bar: drag or tap anywhere along it. [onSeeking] reports the fraction while the finger is
 * down, [onSeek] the final one when it lifts. The thumb only shows while dragging, as in the reference look.
 */
@Composable
fun SeekBar(
    fraction: Float,
    onSeeking: (Float) -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    active: Color = Color.White,
    inactive: Color = Color.White.copy(alpha = 0.25f),
) {
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableStateOf(0f) }
    val seeking by rememberUpdatedState(onSeeking)
    val seek by rememberUpdatedState(onSeek)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset -> seek((offset.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragFraction = (offset.x / size.width).coerceIn(0f, 1f)
                        seeking(dragFraction)
                    },
                    onDragEnd = {
                        dragging = false
                        seek(dragFraction)
                    },
                    onDragCancel = { dragging = false },
                    onHorizontalDrag = { change, _ ->
                        dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                        seeking(dragFraction)
                    },
                )
            },
    ) {
        val shown = if (dragging) dragFraction else fraction.coerceIn(0f, 1f)
        val h = 4.dp.toPx()
        val y = size.height / 2 - h / 2
        drawRoundRect(inactive, Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
        drawRoundRect(active, Offset(0f, y), Size(size.width * shown, h), CornerRadius(h / 2))
        drawCircle(active, radius = if (dragging) 8.dp.toPx() else 6.dp.toPx(), center = Offset(size.width * shown, size.height / 2))
    }
}
