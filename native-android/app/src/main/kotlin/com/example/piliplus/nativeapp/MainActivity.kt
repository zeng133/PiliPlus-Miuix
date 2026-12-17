package com.example.piliplus.nativeapp

import android.os.Bundle
import android.content.pm.ActivityInfo
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.setContent
import androidx.fragment.app.FragmentActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.FlutterEngineCache
import io.flutter.embedding.engine.dart.DartExecutor
import io.flutter.plugin.common.MethodChannel
import com.example.piliplus.nativeapp.data.account.BiliAccountManager
import java.util.ArrayDeque

class MainActivity : FragmentActivity() {
    companion object {
        const val PLAYER_ENGINE_ID = "piliplus_player_engine"
        const val PLAYER_CHANNEL = "com.example.piliplus/player"
    }

    private var playerEngine: FlutterEngine? = null
    private var playerChannel: MethodChannel? = null
    private var flutterPlayerReady = false
    private val pendingPlayerCommands = ArrayDeque<Pair<String, Map<String, Any?>>>()

    /** Installed by the active video-detail Compose destination. */
    var onFlutterPlayerEvent: ((String, Map<String, Any?>) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BiliAccountManager.initialize(applicationContext)
        AppFileLogger.initialize(applicationContext)
        setContent {
            PiliPlusMiuixApp()
        }
    }

    /**
     * Lazy-start Flutter the first time the video page is opened. This keeps
     * the Flutter engine out of memory while users browse the native UI.
     */
    fun ensurePlayerEngine(): FlutterEngine {
        playerEngine?.let { return it }
        val cached = FlutterEngineCache.getInstance().get(PLAYER_ENGINE_ID)
        if (cached != null) {
            playerEngine = cached
            flutterPlayerReady = true
            bindPlayerChannel(cached)
            return cached
        }

        val engine = FlutterEngine(applicationContext)
        engine.navigationChannel.setInitialRoute("/")
        FlutterEngineCache.getInstance().put(PLAYER_ENGINE_ID, engine)
        bindPlayerChannel(engine)
        engine.dartExecutor.executeDartEntrypoint(DartExecutor.DartEntrypoint.createDefault())
        playerEngine = engine
        AppFileLogger.log("INFO", "FlutterHost", "Embedded media_kit Flutter engine started")
        return engine
    }

    private fun bindPlayerChannel(engine: FlutterEngine) {
        val channel = MethodChannel(engine.dartExecutor.binaryMessenger, PLAYER_CHANNEL)
        channel.setMethodCallHandler { call, result ->
            when (call.method) {
                "ready" -> {
                    flutterPlayerReady = true
                    AppFileLogger.log(
                        "INFO",
                        "FlutterHost",
                        "Flutter player handshake ready; queuedCommands=${pendingPlayerCommands.size}",
                    )
                    while (pendingPlayerCommands.isNotEmpty()) {
                        val (method, args) = pendingPlayerCommands.removeFirst()
                        channel.invokeMethod(method, args)
                    }
                    result.success(true)
                }
                "event" -> {
                    val payload = call.arguments as? Map<*, *>
                    val name = payload?.get("name")?.toString().orEmpty()
                    @Suppress("UNCHECKED_CAST")
                    val args = payload?.get("args") as? Map<String, Any?> ?: emptyMap()
                    onFlutterPlayerEvent?.invoke(name, args)
                    result.success(null)
                }
                "log" -> {
                    val payload = call.arguments as? Map<*, *>
                    AppFileLogger.log(
                        level = payload?.get("level")?.toString() ?: "INFO",
                        tag = payload?.get("tag")?.toString() ?: "FlutterPlayer",
                        message = payload?.get("message")?.toString().orEmpty(),
                    )
                    result.success(null)
                }
                else -> result.notImplemented()
            }
        }
        playerChannel = channel
    }

    /** Apply the original PLPlayer left-side brightness gesture to the Activity window. */
    fun setPlayerBrightness(value: Float) {
        val attributes = window.attributes
        attributes.screenBrightness = value.coerceIn(0.01f, 1f)
        window.attributes = attributes
    }

    /** Switch between the normal portrait detail page and immersive landscape playback. */
    fun setPlayerFullscreen(enabled: Boolean) {
        requestedOrientation = if (enabled) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    fun sendPlayerCommand(method: String, arguments: Map<String, Any?> = emptyMap()) {
        runOnUiThread {
            val channel = playerChannel
            if (channel == null || !flutterPlayerReady) {
                pendingPlayerCommands.addLast(method to arguments)
                AppFileLogger.log(
                    "INFO",
                    "FlutterHost",
                    "Queue player command=$method; channelReady=${channel != null}; flutterReady=$flutterPlayerReady; queued=${pendingPlayerCommands.size}",
                )
            } else {
                AppFileLogger.log("INFO", "FlutterHost", "Dispatch player command=$method")
                // Fire-and-forget overload. The player reports open/command
                // failures through the Flutter "event" method channel.
                channel.invokeMethod(method, arguments)
            }
        }
    }

    override fun onDestroy() {
        onFlutterPlayerEvent = null
        super.onDestroy()
        if (!isChangingConfigurations) {
            FlutterEngineCache.getInstance().remove(PLAYER_ENGINE_ID)
            playerEngine?.destroy()
            playerEngine = null
            playerChannel = null
            flutterPlayerReady = false
            pendingPlayerCommands.clear()
        }
    }
}
