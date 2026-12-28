package com.spotioffline.core.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme

/**
 * One song in a list: cover (or [index] number in an album), title, subtitle and an overflow button.
 * The playing song's title is drawn in the accent colour.
 */
@Composable
fun TrackRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    coverModel: Any? = null,
    index: Int? = null,
    isCurrent: Boolean = false,
    onMore: (() -> Unit)? = null,
    moreIcon: ImageVector = SpotiIcons.More,
    moreActive: Boolean = false,
) {
    val colors = SpotiTheme.colors
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (index != null) {
            Text(
                index.toString(),
                style = SpotiTheme.type.body,
                color = if (isCurrent) colors.accent else colors.textSecondary,
                modifier = Modifier.width(28.dp),
            )
        } else {
            CoverImage(coverModel, Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = SpotiTheme.type.itemTitle,
                color = if (isCurrent) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(subtitle, style = SpotiTheme.type.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onMore != null) {
            IconButton(onClick = onMore) { Icon(moreIcon, null, tint = if (moreActive) colors.accent else colors.textSecondary) }
        } else {
            Spacer(Modifier.width(12.dp))
        }
    }
}
