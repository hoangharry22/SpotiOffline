package com.spotioffline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme

/** The large round accent Play/Pause button of collection headers and the full player. */
@Composable
fun PlayButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    container: Color = SpotiTheme.colors.accent,
    content: Color = SpotiTheme.colors.onAccent,
    contentDescription: String? = null,
) {
    Box(
        modifier.size(size).clip(CircleShape).background(container).pressScale(scale = 0.92f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (isPlaying) SpotiIcons.Pause else SpotiIcons.Play,
            contentDescription,
            tint = content,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

/**
 * A plain icon button. [active] draws it in the accent colour with a small dot under it, the way
 * shuffle and repeat show they are on.
 */
@Composable
fun SpotiIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = SpotiTheme.colors.textPrimary,
    active: Boolean = false,
    size: Dp = 24.dp,
) {
    Box(modifier.size(size + 24.dp).pressScale(scale = 0.88f, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription, tint = if (active) SpotiTheme.colors.accent else tint, modifier = Modifier.size(size))
        if (active) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(4.dp).clip(CircleShape)
                    .background(SpotiTheme.colors.accent),
            )
        }
    }
}

/** A pill button with an outline, for secondary actions such as Shuffle or Follow. */
@Composable
fun OutlinePillButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .border(1.dp, SpotiTheme.colors.textMuted, RoundedCornerShape(50))
            .pressScale(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(text, style = SpotiTheme.type.label, color = SpotiTheme.colors.textPrimary)
    }
}
