package com.spotioffline.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.spotioffline.core.common.locale.AppLanguage
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.spotioffline.core.ui.component.PlayButton
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicApp
import com.spotioffline.feature.scanner.MediaScanner
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Asks for access to the device's audio, starts the library scan, then hands over to [MusicApp]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }


    @Inject lateinit var scanner: MediaScanner

    @Inject lateinit var playback: com.spotioffline.feature.playback.PlaybackController

    /** A list tapped on the widget opens the app to play it - see [com.spotioffline.feature.playback.WidgetShelf]. */
    private fun playFromWidget(intent: Intent?) {
        val target = intent?.getStringExtra(com.spotioffline.feature.playback.EXTRA_WIDGET_TARGET) ?: return
        intent.removeExtra(com.spotioffline.feature.playback.EXTRA_WIDGET_TARGET)
        playback.playWidgetTarget(target)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        playFromWidget(intent)
    }

    private val audioPermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private fun hasAudioAccess() =
        ContextCompat.checkSelfPermission(this, audioPermission) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) playFromWidget(intent)
        // Always dark: light system bar icons over the dark background.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            SpotiTheme {
                var granted by remember { mutableStateOf(hasAudioAccess()) }
                val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    granted = hasAudioAccess()
                }
                LaunchedEffect(granted) { if (granted) scanner.requestScan() }
                Box(Modifier.fillMaxSize().background(SpotiTheme.colors.background)) {
                    if (granted) {
                        MusicApp()
                    } else {
                        PermissionScreen {
                            val asks = buildList {
                                add(audioPermission)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            launcher.launch(asks.toTypedArray())
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PermissionScreen(onGrant: () -> Unit) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.grant_access),
                style = SpotiTheme.type.headline,
                color = SpotiTheme.colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.grant_access_body),
                style = SpotiTheme.type.body,
                color = SpotiTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(24.dp))
            PlayButton(isPlaying = false, onClick = onGrant, contentDescription = stringResource(R.string.grant))
        }
    }
}
