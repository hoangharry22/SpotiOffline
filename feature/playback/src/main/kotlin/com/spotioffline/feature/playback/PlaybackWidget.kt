package com.spotioffline.feature.playback

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.os.Bundle
import android.net.Uri
import android.view.View
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import com.spotioffline.core.common.R as CommonR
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
 * The home screen widget: the playing song with its controls, drawn to the size it is given - see [PlaybackWidgets].
 *
 * Its play buttons send media key presses to [PlaybackButtonReceiver], so they work whether or not the app is
 * open, and tapping the rest opens the app. [PlaybackWidgetUpdater] redraws it from the player itself.
 */
class PlaybackWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        PlaybackWidgets.redraw(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        PlaybackWidgets.redraw(context)
    }
}

/**
 * Previous, next, shuffle and repeat, pressed on the widget: put through the app's own controller, as its buttons do.
 * Previous and next cannot go as media keys - media3's receiver passes on only play from Android 8 on.
 */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val playback = EntryPointAccessors.fromApplication<WidgetEntryPoint>(context).playbackController()
        when (intent.action) {
            ACTION_SHUFFLE -> playback.setShuffleEnabled(!PlaybackWidgets.last.shuffle)
            ACTION_REPEAT -> playback.cycleRepeatMode()
            ACTION_PREVIOUS -> playback.skipFromWidget(next = false)
            ACTION_NEXT -> playback.skipFromWidget(next = true)
        }
    }

    companion object {
        const val ACTION_SHUFFLE = "com.spotioffline.widget.SHUFFLE"
        const val ACTION_REPEAT = "com.spotioffline.widget.REPEAT"
        const val ACTION_PREVIOUS = "com.spotioffline.widget.PREVIOUS"
        const val ACTION_NEXT = "com.spotioffline.widget.NEXT"
    }
}

/** Widgets and their receivers are made by the system, not Hilt, so they reach the app through here. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun playbackController(): PlaybackController
    fun widgetShelf(): WidgetShelf
}

/** What the widget shows. */
internal data class WidgetContent(
    val title: String?,
    val artist: String?,
    val isPlaying: Boolean,
    val cover: Bitmap?,
    val background: Int = DEFAULT_BACKGROUND,
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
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

/** The layouts the widget takes, by the cells it spans. */
private enum class WidgetShape { Wide, Large }

internal object PlaybackWidgets {
    /** Kept so a widget added while music plays starts with the song rather than blank. */
    @Volatile
    var last = WidgetContent(null, null, isPlaying = false, cover = null)

    /** The large widget's lists - null until [WidgetShelf] has first worked them out in this process. */
    @Volatile
    var tiles: List<WidgetTile>? = null

    private val TILE_IDS = intArrayOf(
        R.id.widget_tile_0, R.id.widget_tile_1, R.id.widget_tile_2, R.id.widget_tile_3, R.id.widget_tile_4,
        R.id.widget_tile_5, R.id.widget_tile_6, R.id.widget_tile_7, R.id.widget_tile_8, R.id.widget_tile_9,
    )
    private val TILE_COVER_IDS = intArrayOf(
        R.id.widget_tile_cover_0, R.id.widget_tile_cover_1, R.id.widget_tile_cover_2, R.id.widget_tile_cover_3, R.id.widget_tile_cover_4,
        R.id.widget_tile_cover_5, R.id.widget_tile_cover_6, R.id.widget_tile_cover_7, R.id.widget_tile_cover_8, R.id.widget_tile_cover_9,
    )
    private val TILE_LABEL_IDS = intArrayOf(
        R.id.widget_tile_label_0, R.id.widget_tile_label_1, R.id.widget_tile_label_2, R.id.widget_tile_label_3, R.id.widget_tile_label_4,
        R.id.widget_tile_label_5, R.id.widget_tile_label_6, R.id.widget_tile_label_7, R.id.widget_tile_label_8, R.id.widget_tile_label_9,
    )

    fun redraw(context: Context) = draw(context, last)

    fun draw(context: Context, content: WidgetContent) {
        last = content
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, PlaybackWidgetProvider::class.java))
        if (ids.isEmpty()) return
        for (id in ids) {
            val options = manager.getAppWidgetOptions(id)
            // Upright, a widget is as tall as its most height.
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            val shape = if (height >= LARGE_MIN_HEIGHT_DP) WidgetShape.Large else WidgetShape.Wide
            val rows = when {
                shape != WidgetShape.Large -> 0
                height >= TWO_ROWS_MIN_HEIGHT_DP -> 2
                height >= ONE_ROW_MIN_HEIGHT_DP -> 1
                else -> 0
            }
            manager.updateAppWidget(id, views(context, content, shape, rows))
        }
        // The lists are worked out once a process first needs them, then kept up by WidgetShelf itself.
        if (tiles == null) {
            tiles = emptyList()
            EntryPointAccessors.fromApplication<WidgetEntryPoint>(context).widgetShelf().refresh()
        }
    }

    private fun views(context: Context, content: WidgetContent, shape: WidgetShape, rows: Int): RemoteViews {
        val layout = when (shape) {
            WidgetShape.Wide -> R.layout.widget_playback
            WidgetShape.Large -> R.layout.widget_large
        }
        return RemoteViews(context.packageName, layout).apply {
            setInt(R.id.widget_background, "setColorFilter", content.background)
            setTextViewText(R.id.widget_title, content.title ?: context.getString(R.string.widget_nothing_playing))
            setTextViewText(R.id.widget_artist, content.artist ?: context.getString(R.string.widget_tap_to_open))
            // The cover fills the widget's height and stays square, so the gap round it is even on all sides.
            if (content.cover != null) setImageViewBitmap(R.id.widget_cover, squared(content.cover))
            else setImageViewResource(R.id.widget_cover, R.drawable.widget_cover_placeholder)
            setImageViewResource(R.id.widget_play_pause, if (content.isPlaying) R.drawable.widget_pause else R.drawable.widget_play)
            setOnClickPendingIntent(R.id.widget_previous, action(context, WidgetActionReceiver.ACTION_PREVIOUS))
            setOnClickPendingIntent(R.id.widget_play_pause, mediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            setOnClickPendingIntent(R.id.widget_next, action(context, WidgetActionReceiver.ACTION_NEXT))
            openApp(context, null, 0)?.let { open ->
                setOnClickPendingIntent(R.id.widget_root, open)
                setOnClickPendingIntent(R.id.widget_cover, open)
            }
            if (shape == WidgetShape.Large) drawLarge(context, content, rows)
        }
    }

    private fun RemoteViews.drawLarge(context: Context, content: WidgetContent, rows: Int) {
        openApp(context, null, 0)?.let { setOnClickPendingIntent(R.id.widget_app, it) }
        setImageViewResource(
            R.id.widget_repeat,
            if (content.repeatMode == Player.REPEAT_MODE_ONE) CommonR.drawable.icon_repeat_one else CommonR.drawable.icon_repeat,
        )
        setInt(R.id.widget_shuffle, "setColorFilter", if (content.shuffle) ACTIVE else IDLE)
        setInt(R.id.widget_repeat, "setColorFilter", if (content.repeatMode != Player.REPEAT_MODE_OFF) ACTIVE else IDLE)
        setOnClickPendingIntent(R.id.widget_shuffle, action(context, WidgetActionReceiver.ACTION_SHUFFLE))
        setOnClickPendingIntent(R.id.widget_repeat, action(context, WidgetActionReceiver.ACTION_REPEAT))

        setViewVisibility(R.id.widget_rows, if (rows > 0) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.widget_row_2, if (rows > 1) View.VISIBLE else View.GONE)
        val shown = tiles.orEmpty()
        for (i in 0 until rows * 5) {
            val tile = shown.getOrNull(i)
            setViewVisibility(TILE_IDS[i], if (tile != null) View.VISIBLE else View.INVISIBLE)
            if (tile == null) continue
            if (tile.cover != null) setImageViewBitmap(TILE_COVER_IDS[i], tile.cover)
            else setImageViewResource(TILE_COVER_IDS[i], R.drawable.widget_cover_placeholder)
            setTextViewText(TILE_LABEL_IDS[i], tile.label)
            openApp(context, tile.target, i + 1)?.let { setOnClickPendingIntent(TILE_IDS[i], it) }
        }
    }

    /** Opens the app - and, given a [target] from [WidgetShelf], has it play that list there. */
    private fun openApp(context: Context, target: String?, requestCode: Int): PendingIntent? {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        if (target != null) {
            launch.putExtra(EXTRA_WIDGET_TARGET, target)
                // Each tile its own intent, so one's target never stands in for another's.
                .setData(Uri.parse("spotioffline://widget/$requestCode"))
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return PendingIntent.getActivity(context, requestCode, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun action(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        action.hashCode(),
        Intent(action).setComponent(ComponentName(context, WidgetActionReceiver::class.java)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Covers are centre-cropped to a square, since the view sizes itself from the picture's shape. */
    private fun squared(bitmap: Bitmap): Bitmap {
        if (bitmap.width == bitmap.height) return bitmap
        val side = minOf(bitmap.width, bitmap.height)
        return Bitmap.createBitmap(bitmap, (bitmap.width - side) / 2, (bitmap.height - side) / 2, side, side)
    }

    private fun mediaKey(context: Context, keyCode: Int): PendingIntent {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON)
            .setComponent(ComponentName(context, PlaybackButtonReceiver::class.java))
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        return PendingIntent.getBroadcast(context, keyCode, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}

/** The extra a widget's list carries into the app: what to play - see [PlaybackController.playWidgetTarget]. */
const val EXTRA_WIDGET_TARGET = "com.spotioffline.widget.TARGET"

/** Below this height (dp) the widget is one row: the wide layout. */
private const val LARGE_MIN_HEIGHT_DP = 100
/** Heights (dp) from which a row, then two, of lists fit under the song. */
private const val ONE_ROW_MIN_HEIGHT_DP = 205
private const val TWO_ROWS_MIN_HEIGHT_DP = 275
private const val ACTIVE = 0xFF1ED760.toInt()
private const val IDLE = 0xFFD0D0C0.toInt()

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
        if (events.containsAny(Player.EVENT_MEDIA_METADATA_CHANGED, Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED)) redraw()
    }

    private fun redraw() {
        val metadata = player.mediaMetadata
        val key = metadata.artworkUri ?: metadata.artworkData?.contentHashCode()
        fun draw() = PlaybackWidgets.draw(
            context,
            WidgetContent(metadata.title?.toString(), metadata.artist?.toString(), player.isPlaying, cover, background, player.shuffleModeEnabled, player.repeatMode),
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
