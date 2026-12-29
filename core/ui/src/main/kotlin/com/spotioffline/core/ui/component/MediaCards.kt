package com.spotioffline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.core.ui.theme.tileColorFor

/** An album, playlist or mix: square cover over a title and subtitle. A null [width] fills a grid cell. */
@Composable
fun MediaCard(
    title: String,
    subtitle: String?,
    coverModel: Any?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = 140.dp,
    circular: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    Column(modifier.then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth()).pressScale(onClick = onClick, onLongClick = onLongClick)) {
        CoverImage(
            coverModel,
            Modifier.fillMaxWidth().aspectRatio(1f),
            shape = if (circular) CoverShape.Circle else CoverShape.Rounded,
            cornerRadius = 6.dp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            title,
            style = SpotiTheme.type.body.copy(fontWeight = SpotiTheme.type.itemTitle.fontWeight),
            color = SpotiTheme.colors.textPrimary,
            maxLines = if (subtitle == null) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (circular) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = SpotiTheme.type.caption,
                color = SpotiTheme.colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (circular) TextAlign.Center else TextAlign.Start,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** A compact tile for the home screen's "jump back in" grid: small cover on the left, title on the right. */
@Composable
fun ShortcutTile(title: String, coverModel: Any?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(56.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(SpotiTheme.colors.surfaceHighlight)
            .pressScale(scale = 0.98f, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverImage(coverModel, Modifier.size(56.dp), shape = CoverShape.Square)
        Text(
            title,
            style = SpotiTheme.type.label,
            color = SpotiTheme.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp),
        )
    }
}

/** A bright category tile for the search screen, its colour picked from [title] so it stays the same. */
@Composable
fun CategoryTile(title: String, coverModel: Any?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(96.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(tileColorFor(title))
            .pressScale(scale = 0.98f, onClick = onClick),
    ) {
        Text(
            title,
            style = SpotiTheme.type.title.copy(fontSize = SpotiTheme.type.itemTitle.fontSize),
            color = SpotiTheme.colors.textPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(12.dp).fillMaxWidth(0.7f),
        )
        CoverImage(
            coverModel,
            Modifier.size(64.dp).align(Alignment.BottomEnd).padding(0.dp).rotate(25f),
            cornerRadius = 4.dp,
        )
    }
}
