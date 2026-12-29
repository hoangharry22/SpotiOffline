package com.spotioffline.feature.playback.beat

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteOrder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext

/**
 * Each song's beats, worked out once from its file in the background - a few seconds the first time it plays -
 * and kept in the cache, so it is there at once after that. Only asked for while the visualizer is on.
 */
object BeatMaps {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    private var asked: String? = null

    /** The beats of the song last asked for, once worked out: its path and beats. */
    private val _current = MutableStateFlow<Pair<String, Beats>?>(null)
    val current: StateFlow<Pair<String, Beats>?> = _current

    /** Works out [path]'s beats, unless already known, then [next]'s ahead of time. */
    fun request(context: Context, path: String, next: String? = null) {
        if (asked == path) return
        asked = path
        job?.cancel()
        val app = context.applicationContext
        job = scope.launch {
            val beats = beatsOf(app, path) ?: return@launch
            _current.value = path to beats
            if (next != null) beatsOf(app, next)
        }
    }

    private suspend fun beatsOf(context: Context, path: String): Beats? {
        val file = File(path)
        if (!file.exists()) return null
        val cache = File(context.cacheDir, "beats/${(path + file.lastModified() + file.length()).hashCode().toUInt()}-v1")
        read(cache)?.let { return it }
        val beats = runCatching { BeatTracker.track(decode(path) ?: return null, ANALYSIS_RATE) }.getOrNull() ?: return null
        coroutineContext.ensureActive()
        runCatching { write(cache, beats) }
        return beats
    }

    private fun read(file: File): Beats? = runCatching {
        DataInputStream(file.inputStream().buffered()).use { input ->
            val bpm = input.readFloat()
            val n = input.readInt()
            val times = IntArray(n) { input.readInt() }
            val strengths = FloatArray(n) { input.readFloat() }
            Beats(times, strengths, bpm)
        }
    }.getOrNull()

    private fun write(file: File, beats: Beats) {
        file.parentFile?.mkdirs()
        DataOutputStream(file.outputStream().buffered()).use { out ->
            out.writeFloat(beats.bpm)
            out.writeInt(beats.size)
            beats.timesMs.forEach(out::writeInt)
            beats.strengths.forEach(out::writeFloat)
        }
    }

    private const val ANALYSIS_RATE = 22_050

    /** The file's sound, mono, at about [ANALYSIS_RATE] - every [step]th frame averaged down from the file's rate. */
    private suspend fun decode(path: String): FloatArray? {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(path)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return null
            extractor.selectTrack(track)
            val format = extractor.getTrackFormat(track)
            val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            val step = maxOf(1, Math.round(rate / ANALYSIS_RATE.toFloat()))
            val out = FloatArrayBuilder((durationUs / 1_000_000.0 * rate / step).toInt() + ANALYSIS_RATE)
            val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                var float = false
                var inputDone = false
                var acc = 0f
                var accCount = 0
                while (true) {
                    coroutineContext.ensureActive()
                    if (!inputDone) {
                        val i = codec.dequeueInputBuffer(10_000)
                        if (i >= 0) {
                            val buffer = codec.getInputBuffer(i)!!
                            val size = extractor.readSampleData(buffer, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(i, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val o = codec.dequeueOutputBuffer(info, 10_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == android.media.AudioFormat.ENCODING_PCM_FLOAT
                    } else if (o >= 0) {
                        val buffer = codec.getOutputBuffer(o)!!.order(ByteOrder.nativeOrder())
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        val bytes = if (float) 4 else 2
                        val frames = info.size / (bytes * channels)
                        for (frame in 0 until frames) {
                            var sum = 0f
                            for (ch in 0 until channels) sum += if (float) buffer.float else buffer.short / 32768f
                            acc += sum / channels
                            if (++accCount == step) { out.add(acc / step); acc = 0f; accCount = 0 }
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
            } finally {
                runCatching { codec.stop() }
                codec.release()
            }
            return out.toArray()
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            return null
        } finally {
            extractor.release()
        }
    }

    private class FloatArrayBuilder(capacity: Int) {
        private var data = FloatArray(maxOf(capacity, 1024))
        private var size = 0
        fun add(v: Float) {
            if (size == data.size) data = data.copyOf(data.size * 2)
            data[size++] = v
        }
        fun toArray() = data.copyOf(size)
    }
}
