package com.spotioffline.feature.music.common

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import kotlinx.coroutines.launch

/**
 * The user's own rescan: every file read again, even where the device reports nothing changed, and what it found
 * said in a short message either way - so a tap that finds nothing new still answers.
 */
@Composable
fun rememberRescan(vm: MusicViewModel): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return {
        scope.launch {
            val message = runCatching { vm.scanner.rescan(force = true) }.fold(
                onSuccess = { stats ->
                    // A forced scan writes some rows back unchanged, so updates say nothing: only what came and went.
                    if (stats.inserted == 0 && stats.deleted == 0) context.getString(R.string.rescan_nothing_new)
                    else context.getString(R.string.rescan_result, stats.inserted, stats.deleted)
                },
                onFailure = { context.getString(R.string.rescan_failed) },
            )
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
}
