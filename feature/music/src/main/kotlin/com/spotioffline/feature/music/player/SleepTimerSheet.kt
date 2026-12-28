package com.spotioffline.feature.music.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.spotioffline.core.ui.component.OptionsSheet
import com.spotioffline.core.ui.component.SheetOption
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.playback.SleepTimerState
import kotlinx.coroutines.delay

/** Minutes the sleep timer offers. */
private val SLEEP_MINUTES = listOf(5, 10, 15, 30, 45, 60, 90)

/** Picks when playback pauses: after a number of minutes or at the end of this song, or turns the timer off. */
@Composable
fun SleepTimerSheet(vm: MusicViewModel, coverModel: Any?, sleep: SleepTimerState, onDismiss: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sleep.pausesAtMs) {
        while (sleep.pausesAtMs != null) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    val pausesAtMs = sleep.pausesAtMs
    val status = when {
        sleep.pausesAtEndOfTrack -> stringResource(R.string.sleep_status_end_of_track)
        pausesAtMs != null -> {
            val minutesLeft = ((pausesAtMs - now + 59_999) / 60_000).toInt().coerceAtLeast(1)
            pluralStringResource(R.plurals.sleep_status_minutes, minutesLeft, minutesLeft)
        }
        else -> stringResource(R.string.sleep_status_off)
    }
    OptionsSheet(
        title = stringResource(R.string.sleep_timer),
        subtitle = status,
        coverModel = coverModel,
        onDismiss = onDismiss,
        options = buildList {
            SLEEP_MINUTES.forEach { minutes ->
                add(SheetOption(pluralStringResource(R.plurals.sleep_minutes, minutes, minutes), SpotiIcons.Timer, { vm.playback.startSleepTimer(minutes) }))
            }
            add(SheetOption(stringResource(R.string.sleep_end_of_track), SpotiIcons.Music, { vm.playback.startSleepTimerAtEndOfTrack() }, active = sleep.pausesAtEndOfTrack))
            if (sleep.isActive) add(SheetOption(stringResource(R.string.sleep_turn_off), SpotiIcons.Close, { vm.playback.clearSleepTimer() }))
        },
    )
}
