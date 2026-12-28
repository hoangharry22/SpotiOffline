package com.spotioffline.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.theme.SpotiTheme

data class BottomNavItem(val label: String, val icon: ImageVector, val selectedIcon: ImageVector = icon)

/** The bottom tab bar, fading from transparent into the background so content shows through its top. */
@Composable
fun BottomNav(items: List<BottomNavItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val bg = SpotiTheme.colors.background
    Row(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to bg.copy(alpha = 0.6f), 0.5f to bg.copy(alpha = 0.95f), 1f to bg))
            .navigationBarsPadding()
            .padding(top = 8.dp, bottom = 6.dp),
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selected
            val color = if (isSelected) SpotiTheme.colors.textPrimary else SpotiTheme.colors.textSecondary
            Column(
                Modifier.weight(1f).pressScale(scale = 0.9f) { onSelect(index) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(if (isSelected) item.selectedIcon else item.icon, null, tint = color, modifier = Modifier.size(26.dp))
                Spacer(Modifier.height(4.dp))
                Text(item.label, style = SpotiTheme.type.caption.copy(fontSize = SpotiTheme.type.label.fontSize), color = color)
            }
        }
    }
}
