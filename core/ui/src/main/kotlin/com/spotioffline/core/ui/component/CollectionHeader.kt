package com.spotioffline.core.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.color.rememberCoverColor
import com.spotioffline.core.ui.theme.SpotiTheme

/**
 * The top of an album, artist or playlist screen: a gradient tinted from the cover, the cover itself,
 * the title and a subtitle line, then the action row with the Play button on the right.
 *
 * [collapseFraction] (0 = fully shown, 1 = scrolled away) shrinks and fades the cover as the list scrolls.
 */
@Composable
fun CollectionHeader(
    title: String,
    subtitle: String,
    coverModel: Any?,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
    circularCover: Boolean = false,
    collapseFraction: Float = 0f,
    actions: @Composable () -> Unit = {},
) {
    val tint by animateColorAsState(rememberCoverColor(coverModel), label = "headerTint")
    val background = SpotiTheme.colors.background
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to tint, 1f to background))
            .statusBarsPadding()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(48.dp))
        val coverScale = 1f - 0.3f * collapseFraction.coerceIn(0f, 1f)
        CoverImage(
            coverModel,
            Modifier
                .align(Alignment.CenterHorizontally)
                .fillMaxWidth(0.62f)
                .aspectRatio(1f)
                .graphicsLayer {
                    scaleX = coverScale
                    scaleY = coverScale
                    alpha = 1f - collapseFraction.coerceIn(0f, 1f)
                },
            shape = if (circularCover) CoverShape.Circle else CoverShape.Rounded,
        )
        Spacer(Modifier.height(16.dp))
        Text(title, style = SpotiTheme.type.headline, color = SpotiTheme.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            actions()
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            PlayButton(isPlaying = isPlaying, onClick = onPlay)
        }
    }
}
