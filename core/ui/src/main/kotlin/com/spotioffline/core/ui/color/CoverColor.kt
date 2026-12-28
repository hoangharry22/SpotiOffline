package com.spotioffline.core.ui.color

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val cache = ConcurrentHashMap<String, Color>()

/** A muted fallback for covers that are missing or have no usable colour. */
val DefaultCoverColor = Color(0xFF535353)

/**
 * The dominant colour of the cover at [model], darkened so white text stays readable on it - what headers
 * and the full player tint their gradient with. Returns [DefaultCoverColor] until it is known.
 */
@Composable
fun rememberCoverColor(model: Any?): Color {
    val key = model?.toString()
    var color by remember(key) { mutableStateOf(key?.let(cache::get) ?: DefaultCoverColor) }
    val context = LocalContext.current
    LaunchedEffect(key) {
        if (key == null || cache.containsKey(key)) return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context).data(model).size(96).allowHardware(false).build()
            (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
        } ?: return@LaunchedEffect
        val extracted = withContext(Dispatchers.Default) { colorOf(bitmap) }
        cache[key] = extracted
        color = extracted
    }
    return color
}

private fun colorOf(bitmap: Bitmap): Color {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val swatch = palette.vibrantSwatch ?: palette.dominantSwatch ?: palette.mutedSwatch ?: return DefaultCoverColor
    // Pull very bright colours toward black so the gradient never washes out the text above it.
    return lerp(Color(swatch.rgb), Color.Black, 0.35f)
}
