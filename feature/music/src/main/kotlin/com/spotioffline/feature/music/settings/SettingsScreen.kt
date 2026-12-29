package com.spotioffline.feature.music.settings

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.app.Activity
import com.spotioffline.core.common.locale.AppLanguage
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.datastore.PlaybackSettings
import com.spotioffline.core.datastore.VolumeLevelling
import com.spotioffline.core.ui.component.FilterChipRow
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R

@Composable
fun SettingsScreen(
    vm: MusicViewModel,
    onBack: () -> Unit,
    onOpenEqualizer: () -> Unit,
    padding: PaddingValues,
    settings: SettingsViewModel = hiltViewModel(),
) {
    val crossfade by settings.crossfadeSeconds.collectAsStateWithLifecycle()
    val levelling by settings.volumeLevelling.collectAsStateWithLifecycle()
    val skipsSilence by settings.skipsSilence.collectAsStateWithLifecycle()
    val skipsUnplayable by settings.skipsUnplayable.collectAsStateWithLifecycle()
    val restoresQueue by settings.restoresQueue.collectAsStateWithLifecycle()
    val headset by settings.headsetAutoplay.collectAsStateWithLifecycle()
    val bluetooth by settings.bluetoothAutoplay.collectAsStateWithLifecycle()
    val rewind by settings.rewindBeforeSkipBack.collectAsStateWithLifecycle()
    val pausesHistory by settings.pausesListenHistory.collectAsStateWithLifecycle()
    val eq by settings.equalizerChoices.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val version = remember(context) { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() }

    val rescan = com.spotioffline.feature.music.common.rememberRescan(vm)
    val excluded by vm.excludedFolders.collectAsStateWithLifecycle(emptySet())
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        item { SettingsTopBar(stringResource(R.string.settings), onBack) }

        item { SettingsSection(stringResource(R.string.settings_playback)) }
        item {
            SliderRow(
                title = stringResource(R.string.settings_crossfade),
                value = crossfade,
                range = PlaybackSettings.CROSSFADE_RANGE,
                valueText = { if (it == 0) context.getString(R.string.off) else context.resources.getQuantityString(R.plurals.seconds, it, it) },
                onChange = settings::setCrossfadeSeconds,
            )
        }
        item { SwitchRow(stringResource(R.string.settings_skip_silence), stringResource(R.string.settings_skip_silence_summary), skipsSilence, settings::setSkipsSilence) }
        item { SwitchRow(stringResource(R.string.settings_skip_unplayable), null, skipsUnplayable, settings::setSkipsUnplayable) }
        item { SwitchRow(stringResource(R.string.settings_rewind), stringResource(R.string.settings_rewind_summary), rewind, settings::setRewindBeforeSkipBack) }
        item { SwitchRow(stringResource(R.string.settings_restore_queue), null, restoresQueue, settings::setRestoresQueue) }
        item { SwitchRow(stringResource(R.string.settings_headset_autoplay), null, headset, settings::setHeadsetAutoplay) }
        item { SwitchRow(stringResource(R.string.settings_bluetooth_autoplay), null, bluetooth, settings::setBluetoothAutoplay) }

        item { SettingsSection(stringResource(R.string.settings_audio)) }
        item { NavRow(stringResource(R.string.equalizer), stringResource(if (eq.enabled) R.string.on else R.string.off), onOpenEqualizer) }
        item {
            Text(
                stringResource(R.string.settings_volume_levelling),
                style = SpotiTheme.type.body,
                color = SpotiTheme.colors.textPrimary,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            )
            FilterChipRow(
                options = VolumeLevelling.entries,
                selected = levelling,
                label = { stringResource(it.label) },
                onSelect = { settings.setVolumeLevelling(it ?: VolumeLevelling.OFF) },
            )
            Text(
                stringResource(R.string.settings_volume_levelling_summary),
                style = SpotiTheme.type.caption,
                color = SpotiTheme.colors.textSecondary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }

        item { SettingsSection(stringResource(R.string.settings_library)) }
        item { SwitchRow(stringResource(R.string.settings_pause_history), stringResource(R.string.settings_pause_history_summary), pausesHistory, settings::setPausesListenHistory) }
        item { NavRow(stringResource(R.string.rescan), stringResource(R.string.settings_rescan_summary), rescan) }
        item {
            NavRow(
                stringResource(R.string.settings_excluded_folders),
                stringResource(if (excluded.isEmpty()) R.string.settings_excluded_none else R.string.settings_excluded_summary),
                {},
            )
        }
        items(excluded.sorted(), key = { "excluded:$it" }) { path -> ExcludedFolderRow(path) { vm.includeFolder(path) } }

        item { SettingsSection(stringResource(R.string.settings_language)) }
        item {
            var language by remember { mutableStateOf(AppLanguage.current(context)) }
            FilterChipRow(
                options = AppLanguage.SUPPORTED,
                selected = language,
                label = { tag ->
                    when (tag) {
                        AppLanguage.SYSTEM -> stringResource(R.string.language_system)
                        // Each language named in itself, so it can be found whatever is showing.
                        "vi" -> "Tiếng Việt"
                        else -> "English"
                    }
                },
                onSelect = { tag ->
                    val chosen = tag ?: AppLanguage.SYSTEM
                    if (chosen != language) {
                        language = chosen
                        AppLanguage.set(context, chosen)
                        if (AppLanguage.needsRecreate) (context as? Activity)?.recreate()
                    }
                },
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }

        item { SettingsSection(stringResource(R.string.settings_about)) }
        item { NavRow("SpotiOffline", listOfNotNull(version, stringResource(R.string.settings_about_summary)).joinToString(" • "), {}) }
    }
}

private val VolumeLevelling.label: Int
    get() = when (this) {
        VolumeLevelling.OFF -> R.string.off
        VolumeLevelling.TRACK -> R.string.levelling_track
        VolumeLevelling.ALBUM -> R.string.levelling_album
        VolumeLevelling.AUTO -> R.string.levelling_auto
    }

/** A folder left out of the library, by its full path, with a button that takes it back in. */
@Composable
private fun ExcludedFolderRow(path: String, onInclude: () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(com.spotioffline.core.ui.icon.SpotiIcons.Folder, null, tint = SpotiTheme.colors.textSecondary)
        androidx.compose.foundation.layout.Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(path.trimEnd('/').substringAfterLast('/'), style = SpotiTheme.type.body, color = SpotiTheme.colors.textPrimary, maxLines = 1)
            Text(path, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary, maxLines = 2)
        }
        com.spotioffline.core.ui.component.SpotiIconButton(com.spotioffline.core.ui.icon.SpotiIcons.Close, stringResource(R.string.include_folder), onInclude)
    }
}
