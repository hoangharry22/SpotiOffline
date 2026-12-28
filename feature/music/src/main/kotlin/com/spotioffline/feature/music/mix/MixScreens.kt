package com.spotioffline.feature.music.mix

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.spotioffline.core.ui.component.CoverImage
import com.spotioffline.core.ui.component.CoverShape
import com.spotioffline.core.ui.component.pressScale
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.core.ui.theme.TileColors
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.music.common.songsCount
import com.spotioffline.feature.music.detail.CollectionScreen

@Composable
fun mixTitle(mix: Mix): String =
    if (mix.isDiscover) stringResource(R.string.discover_mix) else stringResource(R.string.daily_mix, mix.index)

@Composable
fun mixSubtitle(mix: Mix): String =
    if (mix.isDiscover) stringResource(R.string.discover_mix_subtitle) else stringResource(R.string.mix_subtitle_artists, mix.seedArtists.joinToString(", "))

/** A mix's card: its first cover under a coloured band naming it, so mixes read as a set. */
@Composable
fun MixCard(mix: Mix, onClick: () -> Unit, modifier: Modifier = Modifier, width: Dp = 140.dp) {
    val band = TileColors[(mix.index * 3) % TileColors.size]
    Column(modifier.width(width).pressScale(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(6.dp))) {
            CoverImage(mix.tracks.firstOrNull()?.coverArtUri, Modifier.fillMaxSize(), shape = CoverShape.Square)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to band)))
            Box(Modifier.align(Alignment.TopStart).padding(8.dp).width(6.dp).height(24.dp).background(band))
            Text(
                mixTitle(mix),
                style = SpotiTheme.type.title,
                color = Color.White,
                maxLines = 2,
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(mixSubtitle(mix), style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun MixScreen(vm: MusicViewModel, index: Int, onBack: () -> Unit, padding: PaddingValues) {
    val mixes by vm.mixes.collectAsStateWithLifecycle()
    val mix = mixes.firstOrNull { it.index == index }
    CollectionScreen(
        vm = vm,
        title = mix?.let { mixTitle(it) }.orEmpty(),
        subtitle = listOfNotNull(mix?.let { mixSubtitle(it) }, mix?.let { songsCount(it.tracks.size) }).joinToString(" • "),
        coverModel = mix?.tracks?.firstOrNull()?.coverArtUri,
        tracks = mix?.tracks,
        parent = null,
        onBack = onBack,
        bottomPadding = padding,
    )
}
