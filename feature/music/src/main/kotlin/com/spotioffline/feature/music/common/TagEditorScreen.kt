package com.spotioffline.feature.music.common

import android.app.Activity
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.spotioffline.core.model.Track
import com.spotioffline.core.ui.component.CoverImage
import com.spotioffline.core.ui.component.SpotiIconButton
import com.spotioffline.core.ui.icon.SpotiIcons
import com.spotioffline.core.ui.theme.SpotiTheme
import com.spotioffline.feature.music.MusicViewModel
import com.spotioffline.feature.music.R
import com.spotioffline.feature.scanner.EditableTags
import com.spotioffline.feature.scanner.NewCover
import com.spotioffline.feature.scanner.TagsOfFile
import kotlinx.coroutines.launch

/**
 * Edits [track]'s own tags: its cover, the tags a listener sees, and its lyrics, over a line saying what the file is.
 * Saving asks Android's leave to change the file first, then writes it and closes.
 */
@Composable
fun TagEditorScreen(vm: MusicViewModel, track: Track, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var file by remember { mutableStateOf<TagsOfFile?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf(EditableTags()) }
    var cover by remember { mutableStateOf<NewCover?>(null) }
    var coverPreview by remember { mutableStateOf<Any?>(track.coverArtUri) }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(track.id) {
        file = vm.tagEditor.read(track)
        file?.let { tags = it.tags }
        loaded = true
    }
    BackHandler(onBack = onClose)

    val coverFailed = stringResource(R.string.cover_unreadable)
    val coverSmall = stringResource(R.string.cover_small)
    val saved = stringResource(R.string.tags_saved)
    val failed = stringResource(R.string.tags_save_failed)
    fun write() {
        saving = true
        scope.launch {
            val ok = vm.saveTags(track, tags, cover)
            saving = false
            Toast.makeText(context, if (ok) saved else failed, Toast.LENGTH_SHORT).show()
            if (ok) onClose()
        }
    }
    val allow = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) write()
    }
    val pickCover = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val picked = preparedCover(context, uri)
            if (picked == null) {
                Toast.makeText(context, coverFailed, Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (picked.isSmall) Toast.makeText(context, coverSmall, Toast.LENGTH_LONG).show()
            cover = picked.cover
            coverPreview = picked.cover.data
        }
    }

    Column(Modifier.fillMaxSize().background(SpotiTheme.colors.background).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            SpotiIconButton(SpotiIcons.Back, stringResource(R.string.close), onClose)
            Text(stringResource(R.string.edit_tags_title), style = SpotiTheme.type.itemTitle, color = SpotiTheme.colors.textPrimary, modifier = Modifier.weight(1f))
            val canSave = file != null && !saving && (tags != file?.tags || cover != null)
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (canSave) SpotiTheme.colors.accent else SpotiTheme.colors.surfaceHighlight)
                    .clickable(enabled = canSave) {
                        scope.launch {
                            runCatching { vm.tagEditor.writeRequest(track) }.fold(
                                onSuccess = { request -> if (request == null) write() else allow.launch(IntentSenderRequest.Builder(request).build()) },
                                onFailure = { Toast.makeText(context, failed, Toast.LENGTH_SHORT).show() },
                            )
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = SpotiTheme.colors.onAccent)
                } else {
                    Text(stringResource(R.string.save), style = SpotiTheme.type.label, color = if (canSave) SpotiTheme.colors.onAccent else SpotiTheme.colors.textMuted)
                }
            }
        }
        if (!loaded) return@Column
        val info = file?.info
        if (info == null) {
            Text(
                stringResource(R.string.tags_unreadable),
                style = SpotiTheme.type.body,
                color = SpotiTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(32.dp),
            )
            return@Column
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp)) {
                CoverImage(coverPreview, Modifier.size(160.dp))
                Row(
                    Modifier.align(Alignment.BottomCenter).offset(y = 14.dp).clip(RoundedCornerShape(50)).background(SpotiTheme.colors.textPrimary)
                        .clickable { pickCover.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(SpotiIcons.Edit, null, Modifier.size(16.dp), tint = SpotiTheme.colors.background)
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.change_cover), style = SpotiTheme.type.caption, color = SpotiTheme.colors.background)
                }
            }
            Spacer(Modifier.height(26.dp))
            // What the file is: its place, then its format, size and quality.
            Text(track.path, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textMuted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(
                listOfNotNull(
                    info.format.ifEmpty { null },
                    Formatter.formatShortFileSize(context, info.sizeBytes),
                    info.bitrateKbps.takeIf { it > 0 }?.let { "$it kbps" },
                    info.sampleRateHz.takeIf { it > 0 }?.let { "%.1f kHz".format(it / 1000f) },
                ).joinToString(" • "),
                style = SpotiTheme.type.caption,
                color = SpotiTheme.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 14.dp),
            )
            TagField(stringResource(R.string.tag_title), tags.title) { tags = tags.copy(title = it) }
            TagField(stringResource(R.string.tag_artist), tags.artist) { tags = tags.copy(artist = it) }
            TagField(stringResource(R.string.tag_album), tags.album) { tags = tags.copy(album = it) }
            TagField(stringResource(R.string.tag_composer), tags.composer) { tags = tags.copy(composer = it) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TagField(stringResource(R.string.tag_genre), tags.genre, Modifier.weight(1f)) { tags = tags.copy(genre = it) }
                TagField(stringResource(R.string.tag_year), tags.year, Modifier.weight(1f), number = true) { tags = tags.copy(year = it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TagField(stringResource(R.string.tag_track_number), tags.trackNumber, Modifier.weight(1f), number = true) { tags = tags.copy(trackNumber = it) }
                TagField(stringResource(R.string.tag_disc_number), tags.discNumber, Modifier.weight(1f), number = true) { tags = tags.copy(discNumber = it) }
            }
            TagField(stringResource(R.string.tag_lyrics), tags.lyrics, singleLine = false) { tags = tags.copy(lyrics = it) }
            val changed = tags != file?.tags || cover != null
            Row(
                Modifier.fillMaxWidth().clickable(enabled = changed) {
                    file?.let { tags = it.tags }
                    cover = null
                    coverPreview = track.coverArtUri
                }.padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.tags_restore),
                    style = SpotiTheme.type.caption,
                    color = if (changed) SpotiTheme.colors.textSecondary else SpotiTheme.colors.textMuted,
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** One tag: its name small above what it holds, on a rounded field. */
@Composable
private fun TagField(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    number: Boolean = false,
    singleLine: Boolean = true,
    onChange: (String) -> Unit,
) {
    Column(modifier.padding(bottom = 10.dp).clip(RoundedCornerShape(8.dp)).background(SpotiTheme.colors.surfaceHighlight).padding(horizontal = 12.dp, vertical = 8.dp)) {
        Text(label, style = SpotiTheme.type.caption, color = SpotiTheme.colors.textSecondary)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 3,
            textStyle = SpotiTheme.type.body.copy(color = SpotiTheme.colors.textPrimary),
            cursorBrush = SolidColor(SpotiTheme.colors.accent),
            keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default,
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        )
    }
}

/** The side a new cover is made, in pixels: sharp on a phone's screen, a few hundred kilobytes in the file. */
private const val COVER_SIDE = 640

/** A picture smaller than this on its short side is still taken, with a warning that it may look blurred. */
private const val SMALL_COVER_SIDE = 300

private class PreparedCover(val cover: NewCover, val isSmall: Boolean)

/**
 * The picture at [uri] made into a cover: its middle square, no larger than [COVER_SIDE] a side, as a JPEG - so a photo
 * straight from the camera does not swell the song's file by megabytes. Null where it cannot be read as a picture.
 */
private suspend fun preparedCover(context: android.content.Context, uri: android.net.Uri): PreparedCover? =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            val shortSide = minOf(bounds.outWidth, bounds.outHeight)
            if (shortSide <= 0) return@runCatching null
            // Decoded no larger than needed: a 4000-pixel photo is never held whole.
            var sample = 1
            while (shortSide / (sample * 2) >= COVER_SIDE) sample *= 2
            val decoded = resolver.openInputStream(uri)?.use {
                android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return@runCatching null
            val side = minOf(decoded.width, decoded.height)
            val square = android.graphics.Bitmap.createBitmap(decoded, (decoded.width - side) / 2, (decoded.height - side) / 2, side, side)
            val target = minOf(side, COVER_SIDE)
            val scaled = if (target == side) square else android.graphics.Bitmap.createScaledBitmap(square, target, target, true)
            val bytes = java.io.ByteArrayOutputStream().use { out ->
                scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, out)
                out.toByteArray()
            }
            PreparedCover(NewCover(bytes, "image/jpeg"), isSmall = shortSide < SMALL_COVER_SIDE)
        }.getOrNull()
    }
