package com.spotioffline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.theme.SpotiTheme

/** One pill-shaped filter; selected ones are filled with the accent colour. */
@Composable
fun FilterChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SpotiTheme.colors
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.accent else colors.surfaceHighlight)
            .pressScale(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(text, style = SpotiTheme.type.body, color = if (selected) colors.onAccent else colors.textPrimary)
    }
}

/** A horizontally scrolling row of single-choice filters. Tapping the selected one clears it. */
@Composable
fun <T> FilterChipRow(
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp),
    scrollState: ScrollState = rememberScrollState(),
) {
    Row(
        modifier.horizontalScroll(scrollState).padding(contentPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            FilterChip(label(option), option == selected, onClick = { onSelect(if (option == selected) null else option) })
        }
    }
}
