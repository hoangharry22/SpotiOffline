package com.spotioffline.feature.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import android.view.KeyEvent
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.FutureCallback
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.MoreExecutors

/**
 * The home screen widget: the playing song with previous, play/pause and next.
 *
 * Its buttons send media key presses to [PlaybackButtonReceiver], so they work whether or not the app is
 * open, and tapping the rest opens the app. [PlaybackWidgetUpdater] redraws it from the player itself.
 */
class PlaybackWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        PlaybackWidgets.draw(context, PlaybackWidgets.last)
    }
}

/**
 * Previous and next, pressed on the widget: put through the app's own controller. They cannot go as media keys -
 * media3's receiver passes on only play from Android 8 on.
 */
class WidgetSkipReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val playback = EntryPointAccessors.fromApplication<WidgetEntryPoint>(context).playbackController()
        when (intent.action) {
            ACTION_PREVIOUS -> playback.skipFromWidget(next = false)
            ACTION_NEXT -> playback.skipFromWidget(next = true)
        }
    }

    companion object {
        const val ACTION_PREVIOUS = "com.spotioffline.widget.PREVIOUS"
        const val ACTION_NEXT = "com.spotioffline.widget.NEXT"
    }
}

/** The receiver is made by the system, not Hilt, so it reaches the controller through here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun playbackController(): PlaybackController
}

/** What the widget shows. */
internal data class WidgetContent(
    val title: String?,
    val artist: String?,
    val isPlaying: Boolean,
    val cover: Bitmap?,
    val background: Int = DEFAULT_BACKGROUND,
)

/** The mini player's colour when a cover gives none. */
private val DEFAULT_BACKGROUND = ColorUtils.blendARGB(0xFF535353.toInt(), Color.BLACK, 0.25f)

/**
 * The cover's colour as the in-app mini player shows it: its vibrant (or dominant) colour pulled 35% toward
 * black, then a further 25%, so white text stays readable.
 */
internal fun widgetBackgroundOf(bitmap: Bitmap): Int {
    val palette = Palette.from(bitmap).maximumColorCount(16).generate()
    val swatch = palette.vibrantSwatch ?: palette.dominantSwatch ?: palette.mutedSwatch ?: return DEFAULT_BACKGROUND
    return ColorUtils.blendARGB(ColorUtils.blendARGB(swatch.rgb, Color.BLACK, 0.35f), Color.BLACK, 0.25f)
}

internal object PlaybackWidgets {
    /** Kept so a widget added while music plays starts with the song rather than blank. */
    @Volatile
    var last = WidgetContent(null, null, isPlaying = false, cover = null)

    fun draw(context: Context, content: WidgetContent) {
        last = content
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, PlaybackWidgetProvider::class.java))
        if (ids.isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_playback).apply {
            setInt(R.id.widget_background, "setColorFilter", content.background)
            setTextViewText(R.id.widget_title, content.title ?: context.getString(R.string.widget_nothing_playing))
            setTextViewText(R.id.widget_artist, content.artist ?: context.getString(R.string.widget_tap_to_open))
            // The cover fills the widget's height and stays square, so the gap round it is even on all sides.
            if (content.cover != null) setImageViewBitmap(R.id.widget_cover, squared(content.cover))
            else setImageViewResource(R.id.widget_cover, R.drawable.widget_cover_placeholder)
            setImageViewResource(R.id.widget_play_pause, if (content.isPlaying) R.drawable.widget_pause else R.drawable.widget_play)
            setOnClickPendingIntent(R.id.widget_previous, skip(context, WidgetSkipReceiver.ACTION_PREVIOUS))
            setOnClickPendingIntent(R.id.widget_play_pause, mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            setOnClickPendingIntent(R.id.widget_next, skip(context, WidgetSkipReceiver.ACTION_NEXT))
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                )
            }
        }
        manager.updateAppWidget(ids, views)
    }

    /** Covers are centre-cropped to a square, since the view sizes itself from the picture's shape. */
    private fun squared(bitmap: Bitmap): Bitmap {
        if (bitmap.width == bitmap.height) return bitmap
        val side = minOf(bitmap.width, bitmap.height)
        return Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    }

    private fun skip(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        action.hashCode(),
        Intent(action).setComponent(ComponentName(context, WidgetSkipReceiver::class.java)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun mediaKey(context: Context, keyCode: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(context, PlaybackButtonReceiver::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        return PendingIntent.getBroadcast(context, keyCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/** Follows the player in [PlaybackService] and redraws the widget when the song or play state changes. */
@OptIn(UnstableApi::class)
internal class PlaybackWidgetUpdater(private val context: Context, private val session: MediaSession) : Player.Listener {
    private val player get() = session.player
    private var coverFor: Any? = null
    private var cover: Bitmap? = null
    private var background: Int = DEFAULT_BACKGROUND

    fun attach() {
        player.addListener(this)
        redraw()
    }

    fun detach() {
        player.removeListener(this)
        PlaybackWidgets.draw(context, PlaybackWidgets.last.copy(isPlaying = false))
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(Player.EVENT_MEDIA_METADATA_CHANGED, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) redraw()
    }

    private fun redraw() {
        val metadata = player.mediaMetadata
        val key = metadata.artworkUri ?: metadata.artworkData?.contentHashCode()
        fun draw() = PlaybackWidgets.draw(
            context,
            WidgetContent(metadata.title?.toString(), metadata.artist?.toString(), player.isPlaying, cover, background),
        )
        if (key == coverFor) return draw()
        coverFor = key
        cover = null
        background = DEFAULT_BACKGROUND
        draw()
        val future = session.bitmapLoader.loadBitmapFromMetadata(metadata) ?: return
        Futures.addCallback(future, object : FutureCallback<Bitmap> {
            override fun onSuccess(result: Bitmap) {
                if (coverFor != key) return
                cover = scaled(result)
                background = widgetBackgroundOf(cover!!)
                draw()
            }
            override fun onFailure(t: Throwable) = Unit
        }, MoreExecutors.directExecutor())
    }

    /** Widgets travel to the launcher through a binder, so the cover is kept small. */
    private fun scaled(bitmap: Bitmap): Bitmap {
        val max = 256
        if (bitmap.width <= max && bitmap.height <= max) return bitmap
        val ratio = max.toFloat() / maxOf(bitmap.width, bitmap.height)
        return Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt(), (bitmap.height * ratio).toInt(), true)
    }
}
