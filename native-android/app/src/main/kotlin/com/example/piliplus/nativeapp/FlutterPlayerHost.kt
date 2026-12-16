package com.example.piliplus.nativeapp

import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentContainerView
import io.flutter.embedding.android.FlutterFragment
import io.flutter.embedding.android.RenderMode

private const val PLAYER_FRAGMENT_TAG = "piliplus_flutter_player"

@Composable
internal fun FlutterPlayerHost(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = remember(context) { context.findPiliPlusActivity() }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            val host = activity ?: error("Flutter player requires MainActivity")
            host.ensurePlayerEngine()

            FragmentContainerView(viewContext).apply {
                // This ID must be a stable resource ID. FragmentManager restores
                // fragments by container ID after Activity recreation; a
                // dynamically generated ID can change and orphan the fragment.
                id = R.id.flutter_player_container

                // AndroidView.factory runs before Compose inserts this view into
                // its parent. Committing a Fragment transaction here makes
                // FragmentManager unable to find the container (the crash was:
                // "No view found for id 0x1"). Mount only after window attachment.
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(view: View) {
                        val manager = host.supportFragmentManager
                        if (manager.isDestroyed || manager.isStateSaved) {
                            AppFileLogger.log(
                                "WARN",
                                "FlutterHost",
                                "Skip FlutterFragment attach: FragmentManager is not in an active state",
                            )
                            return
                        }
                        if (manager.findFragmentByTag(PLAYER_FRAGMENT_TAG) != null) return

                        val fragment = FlutterFragment
                            .withCachedEngine(MainActivity.PLAYER_ENGINE_ID)
                            .destroyEngineWithFragment(false)
                            .renderMode(RenderMode.texture)
                            .build<FlutterFragment>()

                        try {
                            manager.beginTransaction()
                                .setReorderingAllowed(true)
                                .add(id, fragment, PLAYER_FRAGMENT_TAG)
                                .commitNow()
                            AppFileLogger.log("INFO", "FlutterHost", "FlutterFragment attached to its container")
                        } catch (exception: Exception) {
                            AppFileLogger.log(
                                "ERROR",
                                "FlutterHost",
                                "FlutterFragment attach failed: ${exception.stackTraceToString()}",
                            )
                        }
                    }

                    override fun onViewDetachedFromWindow(view: View) = Unit
                })
            }
        },
        onRelease = {
            val host = activity ?: return@AndroidView
            val manager = host.supportFragmentManager
            val fragment = manager.findFragmentByTag(PLAYER_FRAGMENT_TAG)
            if (fragment != null && !manager.isDestroyed) {
                try {
                    // Remove synchronously before this container is discarded so
                    // a restored/next detail page cannot inherit a stale host.
                    manager.beginTransaction()
                        .setReorderingAllowed(true)
                        .remove(fragment)
                        .commitNowAllowingStateLoss()
                } catch (exception: Exception) {
                    AppFileLogger.log(
                        "ERROR",
                        "FlutterHost",
                        "FlutterFragment removal failed: ${exception.stackTraceToString()}",
                    )
                }
            }
        },
    )
}

internal tailrec fun Context.findPiliPlusActivity(): MainActivity? = when (this) {
    is MainActivity -> this
    is ContextWrapper -> baseContext.findPiliPlusActivity()
    else -> null
}
