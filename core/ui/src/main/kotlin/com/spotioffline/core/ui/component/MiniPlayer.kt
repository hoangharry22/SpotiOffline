package com.spotioffline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.color.rememberCoverColor
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme

/**
 * The floating bar above the bottom navigation: cover, title and artist, favourite and play/pause,
 * tinted from the cover, with a thin progress line along its bottom edge.
 */
@Composable
fun MiniPlayer(
    title: String,
    artist: String,
    coverModel: Any?,
    isPlaying: Boolean,
    progress: Float,
    onClick: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    playLabel: String? = null,
) {
    val tint = lerp(rememberCoverColor(coverModel), Color.Black, 0.25f)
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(tint)
            .pressScale(scale = 0.99f, onClick = onClick),
    ) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(coverModel, Modifier.size(40.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = SpotiTheme.type.label.copy(fontSize = SpotiTheme.type.body.fontSize), color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (onToggleFavorite != null) {
                SpotiIconButton(
                    if (isFavorite) SpotiIcons.Heart else SpotiIcons.HeartOutline,
                    null,
                    onToggleFavorite,
                    tint = if (isFavorite) SpotiTheme.colors.accent else SpotiTheme.colors.textPrimary,
                )
            }
            SpotiIconButton(if (isPlaying) SpotiIcons.Pause else SpotiIcons.Play, playLabel, onPlayPause, size = 28.dp)
        }
        // Progress line, inset to the rounded corners.
        Box(Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp).fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.25f)))
        Box(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp)
                .fillMaxWidth(progress.coerceIn(0f, 1f)).height(2.dp).background(Color.White),
        )
    }
}
