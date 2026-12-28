package com.spotioffline.feature.music.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.datastore.EqualizerSelection
import com.spotioffline.core.datastore.EqualizerSound
import com.spotioffline.core.ui.component.FilterChipRow
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.R
import com.spotioffline.feature.playback.resampleBandLevels
import java.util.Locale

/** A preset chip: flat, or one of the device's own presets by index. */
private data class Preset(val index: Int?, val name: String)

@Composable
fun EqualizerScreen(onBack: () -> Unit, padding: PaddingValues, settings: SettingsViewModel = hiltViewModel()) {
    val choices by settings.equalizerChoices.collectAsStateWithLifecycle()
    val capabilities by settings.equalizer.capabilities.collectAsStateWithLifecycle()
    val flat = stringResource(R.string.equalizer_flat)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item { SettingsTopBar(stringResource(R.string.equalizer), onBack) }
        item { SwitchRow(stringResource(R.string.equalizer_enable), null, choices.enabled, settings::setEqualizerEnabled) }

        val caps = capabilities
        if (caps == null) {
            item {
                Text(
                    stringResource(R.string.equalizer_unavailable),
                    style = SpotiTheme.type.body,
                    color = SpotiTheme.colors.textSecondary,
                    modifier = Modifier.padding(16.dp),
                )
            }
            return@LazyColumn
        }

        val presets = listOf(Preset(null, flat)) + caps.presetNames.mapIndexed { i, name -> Preset(i, name) }.filterNot { it.name.equals(flat, ignoreCase = true) || it.name.equals("Flat", ignoreCase = true) }
        val selected = when (val s = choices.selection) {
            EqualizerSelection.Flat -> presets.first()
            is EqualizerSelection.SystemPreset -> presets.firstOrNull { it.index == s.index }
            else -> null
        }
        item {
            SettingsSection(stringResource(R.string.equalizer_presets))
            FilterChipRow(
                options = presets,
                selected = selected,
                label = { it.name },
                onSelect = { preset ->
                    val p = preset ?: return@FilterChipRow
                    if (p.index == null) settings.applyFlat() else settings.applySystemPreset(p.index)
                },
                modifier = Modifier.padding(vertical = 4.dp),
            )
        }

        val range = caps.bandLevelRangeMb
        val levels = choices.sound.bandLevelsMb.takeIf { it.isNotEmpty() }
            ?.let { resampleBandLevels(it, caps.bandCount) }
            ?: List(caps.bandCount) { 0 }
        item { SettingsSection(stringResource(R.string.equalizer_bands)) }
        itemsIndexed(caps.centerFrequenciesHz) { band, hz ->
            SliderRow(
                title = frequencyLabel(hz),
                value = levels[band],
                range = range,
                valueText = { String.format(Locale.US, "%+.1f dB", it / 100f) },
                onChange = { mb -> settings.setBandLevels(levels.toMutableList().also { it[band] = mb }) },
                enabled = choices.enabled,
            )
        }

        item { SettingsSection(stringResource(R.string.equalizer_effects)) }
        item {
            SliderRow(
                title = stringResource(R.string.equalizer_bass_boost),
                value = if (choices.sound.bassBoostEnabled) choices.sound.bassBoostStrength else 0,
                range = EqualizerSound.STRENGTH_RANGE,
                valueText = { "${it / 10}%" },
                onChange = settings::setBassBoost,
                enabled = choices.enabled,
            )
        }
        item {
            SliderRow(
                title = stringResource(R.string.equalizer_virtualizer),
                value = if (choices.sound.virtualizerEnabled) choices.sound.virtualizerStrength else 0,
                range = EqualizerSound.STRENGTH_RANGE,
                valueText = { "${it / 10}%" },
                onChange = settings::setVirtualizer,
                enabled = choices.enabled,
            )
        }
    }
}

/** A band's centre, as "60 Hz" or "14 kHz". */
private fun frequencyLabel(hz: Int): String {
    return if (hz >= 1000) String.format(Locale.US, "%.1f kHz", hz / 1000f).replace(".0 ", " ") else "$hz Hz"
}
