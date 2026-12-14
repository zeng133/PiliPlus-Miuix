package com.example.piliplus.nativeapp

import android.content.Context
import android.util.AttributeSet
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import dev.jdtech.mpv.MPVLib
import kotlin.math.max

internal data class NativeMpvPlaybackState(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val speed: Double = 1.0,
    val error: String? = null,
)

/**
 * Thin Android surface/controller around the same libmpv engine family used
 * by original PiliPlus' media_kit player.
 *
 * DASH video and audio are connected using mpv's EDL input format, matching
 * the original PLPlayer data-source adapter. This class deliberately owns
 * only the playback engine; Compose owns the visible controls.
 */
internal class NativeMpvSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : SurfaceView(context, attrs), SurfaceHolder.Callback {

    var onPlaybackState: ((NativeMpvPlaybackState) -> Unit)? = null

    private var mpv: MPVLib? = null
    private var surfaceReady = false
    private var released = false
    private var pendingSeekMs = 0L
    private var lastSourceRequestId: Long? = null

    private var videoUrls: List<String> = emptyList()
    private var audioUrls: List<String> = emptyList()
    private var videoVariantIndex = 0
    private var audioVariantIndex = 0
    private var videoWidth = 0
    private var videoHeight = 0
    private var videoOutputEnabled = false
    @Volatile private var lastMpvErrorSummary: String? = null

    @Volatile
    private var playbackState = NativeMpvPlaybackState()

    private val logObserver = object : MPVLib.LogObserver {
        override fun logMessage(prefix: String, level: Int, text: String) {
            val message = text.trim()
            when {
                level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR -> {
                    // Keep the full message in logcat for diagnosis, but never
                    // render a signed CDN URL over the entire video viewport.
                    Log.e(TAG, "$prefix: $message")
                    lastMpvErrorSummary = "$prefix: " +
                        message.replace(Regex("https?://\\S+"), "<媒体地址已隐藏>")
                            .take(140)
                }
                level <= MPVLib.MpvLogLevel.MPV_LOG_LEVEL_WARN -> {
                    Log.w(TAG, "$prefix: $message")
                }
            }
        }
    }

    private val observer = object : MPVLib.EventObserver {
        override fun event(eventId: Int) {
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    val seek = pendingSeekMs
                    pendingSeekMs = 0L
                    if (seek > 0L) {
                        runCatching {
                            mpv?.command(arrayOf("seek", "%.3f".format(java.util.Locale.US, seek / 1000.0), "absolute+exact"))
                        }.onFailure { Log.w(TAG, "Initial seek failed", it) }
                    }
                    lastMpvErrorSummary = null
                    runCatching { mpv?.setPropertyBoolean("pause", false) }
                    publish { it.copy(error = null, isBuffering = false) }
                }
                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                    publish { it.copy(isBuffering = false, error = null) }
                }
            }
        }

        override fun eventEndFile(reason: Int, error: Int) {
            if (reason == MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_ERROR) {
                Log.e(TAG, "MPV end-file error=$error reason=$reason")
                if (tryNextCdn()) return
                val detail = lastMpvErrorSummary
                publish {
                    it.copy(
                        isBuffering = false,
                        error = detail ?: "视频流打开失败（MPV 错误码 $error）",
                    )
                }
            } else if (reason == MPVLib.MpvEndFileReason.MPV_END_FILE_REASON_EOF) {
                publish { it.copy(isPlaying = false, isBuffering = false) }
            }
        }

        override fun eventProperty(property: String, value: Double) {
            when (property) {
                "time-pos" -> publish { it.copy(positionMs = (value * 1000.0).toLong().coerceAtLeast(0L)) }
                "duration" -> publish { it.copy(durationMs = (value * 1000.0).toLong().coerceAtLeast(0L)) }
                "speed" -> publish { it.copy(speed = value.takeIf { rate -> rate > 0 } ?: 1.0) }
            }
        }

        override fun eventProperty(property: String, value: Boolean) {
            when (property) {
                "pause" -> publish { it.copy(isPlaying = !value) }
                "paused-for-cache" -> publish { it.copy(isBuffering = value) }
            }
        }

        override fun eventProperty(property: String, value: Long) {
            when (property) {
                "cache-buffering-state" -> publish { it.copy(isBuffering = value in 0L..99L) }
                "video-params/w" -> {
                    videoWidth = value.toInt().coerceAtLeast(0)
                    resizeSurfaceToVideoParams()
                }
                "video-params/h" -> {
                    videoHeight = value.toInt().coerceAtLeast(0)
                    resizeSurfaceToVideoParams()
                }
            }
        }
    }

    init {
        // Initialize the native handle before registering; SurfaceHolder may
        // synchronously report an already-created surface from addCallback().
        initializeMpv(context.applicationContext)
        holder.addCallback(this)
    }

    private fun initializeMpv(appContext: Context) {
        val instance = MPVLib.create(appContext)
            ?: throw IllegalStateException("libmpv 初始化失败")
        mpv = instance

        // Match original PiliPlus media_kit AndroidVideoController defaults:
        // keep VO disabled until a Surface has been attached and its size is known.
        val options = linkedMapOf(
            "config" to "no",
            "profile" to "fast",
            "vo" to "null",
            "vid" to "auto",
            "hwdec" to "auto-safe",
            "hwdec-codecs" to "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1",
            "opengl-es" to "yes",
            "gpu-context" to "android",
            "force-window" to "yes",
            "sub-use-margins" to "no",
            "sub-font-provider" to "none",
            "sub-scale-with-window" to "yes",
            "ao" to "audiotrack,opensles",
            "audio-set-media-role" to "yes",
            "tls-verify" to "yes",
            "user-agent" to USER_AGENT,
            "referrer" to "https://www.bilibili.com/",
            "cache" to "yes",
            "demuxer-max-bytes" to (64L * 1024L * 1024L).toString(),
            "demuxer-max-back-bytes" to (64L * 1024L * 1024L).toString(),
            "network-timeout" to "30",
        )
        options.forEach { (name, value) ->
            val result = instance.setOptionString(name, value)
            if (result < 0) Log.w(TAG, "mpv option rejected: $name=$value (code=$result)")
        }

        instance.requestLogMessages("warn")
        instance.init()
        instance.addLogObserver(logObserver)
        // PiliPlus calls media_kit Player.setMediaHeader after initialization.
        // Apply the same properties at runtime instead of relying only on
        // option parsing before mpv_initialize().
        instance.setPropertyString("user-agent", USER_AGENT)
        instance.setPropertyString("referrer", REFERER)
        // force-window is a runtime property after mpv_initialize().
        instance.setPropertyBoolean("force-window", false)
        instance.addObserver(observer)
        instance.observeProperty("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        instance.observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        instance.observeProperty("video-params/w", MPVLib.MpvFormat.MPV_FORMAT_INT64)
        instance.observeProperty("video-params/h", MPVLib.MpvFormat.MPV_FORMAT_INT64)
        instance.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
        instance.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
        instance.observeProperty("speed", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
        instance.observeProperty("cache-buffering-state", MPVLib.MpvFormat.MPV_FORMAT_INT64)
    }

    fun setSource(
        requestId: Long,
        videoStreamUrls: List<String>,
        audioStreamUrls: List<String>,
        startPositionMs: Long = 0L,
    ) {
        if (released) return
        require(videoStreamUrls.isNotEmpty()) { "没有可播放的视频地址" }
        if (requestId == lastSourceRequestId) return

        lastSourceRequestId = requestId
        videoUrls = videoStreamUrls.filter { it.isNotBlank() }.distinct()
        audioUrls = audioStreamUrls.filter { it.isNotBlank() }.distinct()
        videoVariantIndex = 0
        audioVariantIndex = 0
        pendingSeekMs = max(0L, startPositionMs)
        publish { it.copy(positionMs = pendingSeekMs, error = null, isBuffering = true) }
        if (surfaceReady) loadCurrentVariant()
    }

    private fun buildEdlSource(videoUrl: String, audioUrl: String?): String {
        if (audioUrl.isNullOrBlank()) return videoUrl
        // This is the exact EDL layout used by PLPlayerController._createVideoController.
        return "edl://!no_chapters;%${videoUrl.length}%$videoUrl;!new_stream;!no_chapters;%${audioUrl.length}%$audioUrl"
    }

    private fun loadCurrentVariant() {
        val instance = mpv ?: return
        if (!surfaceReady || videoUrls.isEmpty()) return
        val video = videoUrls.getOrNull(videoVariantIndex) ?: return
        val audio = audioUrls.getOrNull(audioVariantIndex)
        val source = buildEdlSource(video, audio)
        lastMpvErrorSummary = null
        publish { it.copy(isBuffering = true, error = null, positionMs = pendingSeekMs) }
        Log.i(
            TAG,
            "Opening PLPlayer-style EDL: video ${videoVariantIndex + 1}/${videoUrls.size}, audio ${audioVariantIndex + 1}/${audioUrls.size.coerceAtLeast(1)}",
        )
        try {
            val result = instance.command(arrayOf("loadfile", source, "replace"))
            if (result < 0 && !tryNextCdn()) {
                publish { it.copy(isBuffering = false, error = "MPV 拒绝播放源（错误码 $result）") }
            }
        } catch (error: Exception) {
            if (!tryNextCdn()) {
                publish { it.copy(isBuffering = false, error = error.message ?: "MPV 打开视频流失败") }
            }
        }
    }

    private fun tryNextCdn(): Boolean {
        if (videoUrls.isEmpty()) return false
        if (videoVariantIndex + 1 < videoUrls.size) {
            videoVariantIndex += 1
        } else if (audioUrls.isNotEmpty() && audioVariantIndex + 1 < audioUrls.size) {
            videoVariantIndex = 0
            audioVariantIndex += 1
        } else {
            return false
        }
        Log.w(
            TAG,
            "Retrying PLPlayer CDN combination: video ${videoVariantIndex + 1}/${videoUrls.size}, audio ${audioVariantIndex + 1}/${audioUrls.size.coerceAtLeast(1)}",
        )
        loadCurrentVariant()
        return true
    }

    fun togglePlayback() {
        val paused = mpv?.getPropertyBoolean("pause") ?: false
        runCatching { mpv?.setPropertyBoolean("pause", !paused) }
    }

    fun play() {
        runCatching { mpv?.setPropertyBoolean("pause", false) }
    }

    fun pause() {
        runCatching { mpv?.setPropertyBoolean("pause", true) }
    }

    fun seekTo(positionMs: Long) {
        val seconds = (positionMs.coerceAtLeast(0L) / 1000.0)
        runCatching {
            mpv?.command(arrayOf("seek", "%.3f".format(java.util.Locale.US, seconds), "absolute+exact"))
        }
    }

    fun setPlaybackSpeed(speed: Double) {
        val safeSpeed = speed.coerceIn(0.25, 4.0)
        runCatching { mpv?.setPropertyDouble("speed", safeSpeed) }
    }

    fun setVolume(volume: Int) {
        runCatching { mpv?.setPropertyDouble("volume", volume.coerceIn(0, 100).toDouble()) }
    }

    fun release() {
        if (released) return
        released = true
        holder.removeCallback(this)
        mpv?.removeObserver(observer)
        mpv?.removeLogObserver(logObserver)
        mpv?.destroy()
        mpv = null
        surfaceReady = false
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val instance = mpv ?: return
        try {
            instance.attachSurface(holder.surface)
            surfaceReady = true
            videoOutputEnabled = false
            // Keep vo=null until media_kit's video-params stage has supplied
            // the actual decoded dimensions and the Surface buffer is sized.
            if (videoWidth > 0 && videoHeight > 0) resizeSurfaceToVideoParams()
            if (videoUrls.isNotEmpty()) loadCurrentVariant()
        } catch (error: Exception) {
            publish { it.copy(isBuffering = false, error = error.message ?: "MPV 视频画面初始化失败") }
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        val targetWidth = videoWidth.takeIf { it > 0 } ?: width
        val targetHeight = videoHeight.takeIf { it > 0 } ?: height
        applySurfaceSize(targetWidth, targetHeight)
    }

    private fun resizeSurfaceToVideoParams() {
        val width = videoWidth
        val height = videoHeight
        if (width <= 0 || height <= 0) return
        post {
            if (!surfaceReady || released) return@post
            runCatching {
                holder.setFixedSize(width, height)
                applySurfaceSize(width, height)
                mpv?.refreshSurface()
                if (!videoOutputEnabled) {
                    val instance = mpv ?: return@runCatching
                    // The Surface is attached (wid is set), its real video size
                    // is known, and only now should mpv create the GPU output.
                    val voResult = instance.setOptionString("vo", "gpu")
                    if (voResult < 0) {
                        throw IllegalStateException("启用 MPV GPU 输出失败：$voResult")
                    }
                    instance.setPropertyBoolean("force-window", true)
                    videoOutputEnabled = true
                    Log.i(TAG, "MPV GPU output enabled at ${width}x$height")
                }
            }.onFailure { Log.w(TAG, "Unable to configure MPV surface at ${width}x$height", it) }
        }
    }

    private fun applySurfaceSize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        runCatching { mpv?.setPropertyString("android-surface-size", "${width}x$height") }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        videoOutputEnabled = false
        runCatching {
            mpv?.setOptionString("vo", "null")
            mpv?.setPropertyBoolean("force-window", false)
            mpv?.detachSurface()
        }
    }

    private fun publish(transform: (NativeMpvPlaybackState) -> NativeMpvPlaybackState) {
        playbackState = transform(playbackState)
        post { onPlaybackState?.invoke(playbackState) }
    }

    companion object {
        private const val TAG = "NativeMpv"
        // Same desktop user-agent as original PiliPlus BrowserUa.pc.
        private const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.2 Safari/605.1.15"
        private const val REFERER = "https://www.bilibili.com"
    }
}
