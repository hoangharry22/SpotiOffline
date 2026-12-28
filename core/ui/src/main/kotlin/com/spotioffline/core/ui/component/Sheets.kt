package com.spotioffline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.theme.SpotiTheme

/** One action in an [OptionsSheet]. */
data class SheetOption(val label: String, val icon: ImageVector, val onClick: () -> Unit, val active: Boolean = false)

/**
 * A bottom sheet listing actions for one item, headed by its cover and name. Picking an option closes
 * the sheet first, then runs the action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionsSheet(
    title: String,
    subtitle: String?,
    coverModel: Any?,
    options: List<SheetOption>,
    onDismiss: () -> Unit,
    circularCover: Boolean = false,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SpotiTheme.colors.surfaceRaised,
        dragHandle = { SheetHandle() },
    ) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverImage(coverModel, Modifier.size(48.dp), shape = if (circularCover) CoverShape.Circle else CoverShape.Rounded)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subtitle != null) {
                        Text(subtitle, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            HorizontalDivider(color = SpotiTheme.colors.divider, modifier = Modifier.padding(vertical = 8.dp))
            options.forEach { option ->
                Row(
                    Modifier.fillMaxWidth().clickable {
                        onDismiss()
                        option.onClick()
                    }.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        option.icon,
                        null,
                        tint = if (option.active) SpotiTheme.colors.accent else SpotiTheme.colors.textSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(16.dp))
                    Text(option.label, style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SheetHandle() {
    Box(Modifier.padding(vertical = 10.dp).width(36.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(SpotiTheme.colors.textMuted))
}
