package com.spotioffline.feature.music.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.spotioffline.core.ui.component.SeekBar
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.R
import kotlin.math.roundToInt

@Composable
internal fun SettingsTopBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        SpotiIconButton(SpotiIcons.Back, stringResource(R.string.back), onBack)
        Text(title, style = SpotiTheme.type.title, color = SpotiTheme.colors.textPrimary, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
internal fun SettingsSection(title: String) {
    Text(
        title,
        style = SpotiTheme.type.itemTitle,
        color = SpotiTheme.colors.textPrimary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
internal fun SwitchRow(title: String, summary: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = SpotiTheme.type.body, color = SpotiTheme.colors.textPrimary)
            if (summary != null) Text(summary, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = SpotiTheme.colors.accent,
                uncheckedThumbColor = Color(0xFFB3B3B3),
                uncheckedTrackColor = Color(0xFF3E3E3E),
                uncheckedBorderColor = Color.Transparent,
            ),
        )
    }
}

@Composable
internal fun NavRow(title: String, summary: String?, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(title, style = SpotiTheme.type.body, color = SpotiTheme.colors.textPrimary)
        if (summary != null) Text(summary, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary)
    }
}

/** A labelled slider over a whole-number [range], showing [valueText] of the value being set. */
@Composable
internal fun SliderRow(
    title: String,
    value: Int,
    range: IntRange,
    valueText: (Int) -> String,
    onChange: (Int) -> Unit,
    enabled: Boolean = true,
) {
    var shown by remember(value) { mutableIntStateOf(value) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = SpotiTheme.type.body, color = SpotiTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(valueText(shown), style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary)
        }
        Spacer(Modifier.height(10.dp))
        val span = (range.last - range.first).coerceAtLeast(1)
        fun toValue(f: Float) = (range.first + f * span).roundToInt().coerceIn(range)
        SeekBar(
            fraction = (value - range.first).toFloat() / span,
            onSeeking = { shown = toValue(it) },
            onSeek = { if (enabled) onChange(toValue(it)) },
            active = if (enabled) SpotiTheme.colors.accent else Color.Gray,
        )
    }
}
