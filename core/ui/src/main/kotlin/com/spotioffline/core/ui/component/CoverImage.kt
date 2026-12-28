package com.spotioffline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme

enum class CoverShape { Square, Rounded, Circle }

/**
 * A cover picture, or a placeholder with [fallbackIcon] while it loads or when there is none.
 * Size it with [modifier]; [CoverShape.Circle] is for artists.
 */
@Composable
fun CoverImage(
    model: Any?,
    modifier: Modifier = Modifier,
    shape: CoverShape = CoverShape.Rounded,
    cornerRadius: Dp = 4.dp,
    fallbackIcon: ImageVector = SpotiIcons.Music,
) {
    val clip: Shape = when (shape) {
        CoverShape.Square -> RoundedCornerShape(0.dp)
        CoverShape.Rounded -> RoundedCornerShape(cornerRadius)
        CoverShape.Circle -> CircleShape
    }
    var failed by remember(model) { mutableStateOf(model == null) }
    Box(modifier.clip(clip).background(SpotiTheme.colors.placeholder), contentAlignment = Alignment.Center) {
        if (model is CoverCollage) {
            // Four covers in a 2x2 grid, as Spotify shows a playlist of several albums.
            Column(Modifier.fillMaxSize()) {
                for (row in 0..1) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        for (col in 0..1) {
                            AsyncImage(
                                model = model.uris[row * 2 + col],
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.weight(1f).fillMaxSize(),
                            )
                        }
                    }
                }
            }
        } else if (failed) {
            Icon(fallbackIcon, null, tint = SpotiTheme.colors.textMuted, modifier = Modifier.fillMaxWidth(0.4f))
        } else {
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Four covers shown as one, in a 2x2 grid - see [coverOf]. */
data class CoverCollage(val uris: List<String>) {
    override fun toString() = uris.first()
}

/** The picture for a collection of [uris]: a collage of the first four once there are four, else the first alone. */
fun coverOf(uris: List<String>): Any? = if (uris.size >= 4) CoverCollage(uris.take(4)) else uris.firstOrNull()
