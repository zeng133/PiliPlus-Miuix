package com.example.piliplus.nativeapp

import android.content.Context
import android.content.ContextWrapper
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentContainerView
import io.flutter.embedding.android.FlutterFragment
import io.flutter.embedding.android.RenderMode

@Composable
internal fun FlutterPlayerHost(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val containerId = remember { View.generateViewId() }
    val fragmentTag = remember(containerId) { "piliplus_flutter_player_$containerId" }
    val activity = remember(context) { context.findPiliPlusActivity() }

    AndroidView(
        modifier = modifier,
        factory = { viewContext ->
            val host = activity ?: error("Flutter player requires MainActivity")
            host.ensurePlayerEngine()
            FragmentContainerView(viewContext).apply {
                id = containerId
                val manager = host.supportFragmentManager
                if (manager.findFragmentByTag(fragmentTag) == null) {
                    val fragment = FlutterFragment
                        .withCachedEngine(MainActivity.PLAYER_ENGINE_ID)
                        .destroyEngineWithFragment(false)
                        .renderMode(RenderMode.texture)
                        .build<FlutterFragment>()
                    manager.beginTransaction()
                        .setReorderingAllowed(true)
                        .add(id, fragment, fragmentTag)
                        .commitNow()
                }
            }
        },
        onRelease = {
            val host = activity ?: return@AndroidView
            val manager = host.supportFragmentManager
            manager.findFragmentByTag(fragmentTag)?.let { fragment ->
                manager.beginTransaction()
                    .setReorderingAllowed(true)
                    .remove(fragment)
                    .commitAllowingStateLoss()
            }
        },
    )
}

internal tailrec fun Context.findPiliPlusActivity(): MainActivity? = when (this) {
    is MainActivity -> this
    is ContextWrapper -> baseContext.findPiliPlusActivity()
    else -> null
}
