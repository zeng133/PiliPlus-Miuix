package com.example.piliplus.nativeapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.VideoDetail
import com.example.piliplus.nativeapp.data.repository.VideoDetailRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NativeVideoDetailScreen(aid: Long, bvid: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { VideoDetailRepository() }
    val scope = rememberCoroutineScope()
    var detail by remember(aid, bvid) { mutableStateOf<VideoDetail?>(null) }
    var playUrl by remember(aid, bvid) { mutableStateOf<String?>(null) }
    var selectedCid by remember(aid, bvid) { mutableStateOf(0L) }
    var loading by remember(aid, bvid) { mutableStateOf(true) }
    var playLoading by remember(aid, bvid) { mutableStateOf(false) }
    var error by remember(aid, bvid) { mutableStateOf<String?>(null) }
    var playError by remember(aid, bvid) { mutableStateOf<String?>(null) }
    var currentPosition by remember { mutableStateOf(0L) }
    var totalDuration by remember { mutableStateOf(0L) }
    var isPlaying by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var expandedDescription by remember { mutableStateOf(false) }

    fun loadStream(video: VideoDetail, cid: Long) {
        selectedCid = cid
        playLoading = true
        playError = null
        playUrl = null
        scope.launch {
            try {
                playUrl = repository.loadPlayUrl(video.aid, cid, video.bvid)
            } catch (e: Exception) {
                playError = e.message ?: "获取播放地址失败"
            } finally {
                playLoading = false
            }
        }
    }

    LaunchedEffect(aid, bvid) {
        loading = true
        error = null
        detail = null
        try {
            val video = repository.load(aid, bvid)
            detail = video
            val cid = video.parts.firstOrNull()?.cid?.takeIf { it > 0L } ?: video.cid
            if (cid > 0L) loadStream(video, cid)
        } catch (e: Exception) {
            error = e.message ?: "视频详情加载失败"
        } finally {
            loading = false
        }
    }

    val exoPlayer = remember(context, bvid) {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(
                mapOf(
                    "Referer" to "https://www.bilibili.com/video/$bvid/",
                    "Origin" to "https://www.bilibili.com",
                    "Accept" to "*/*",
                ),
            )
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(context).setDataSourceFactory(httpFactory))
            .build()
    }
    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                totalDuration = exoPlayer.duration.coerceAtLeast(0L)
            }
            override fun onPlayerError(error: PlaybackException) {
                playError = "播放器错误（${error.errorCodeName}）：${error.message ?: "未知错误"}"
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }
    LaunchedEffect(playUrl) {
        val url = playUrl ?: return@LaunchedEffect
        exoPlayer.setMediaItem(MediaItem.fromUri(url))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }
    LaunchedEffect(controlsVisible, isPlaying) {
        if (controlsVisible && isPlaying) {
            delay(3500)
            controlsVisible = false
        }
    }
    LaunchedEffect(exoPlayer) {
        while (true) {
            currentPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            totalDuration = exoPlayer.duration.coerceAtLeast(0L)
            delay(500)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            // Original detail-page hierarchy: player header first, then a separate
            // scrolling introduction panel. Player controls never cover metadata.
            Box(modifier = Modifier.fillMaxWidth().background(Color.Black)) {
                AndroidView(
                    factory = { viewContext ->
                        PlayerView(viewContext).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = exoPlayer
                            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                        }
                    },
                    update = { view ->
                        view.useController = false
                        view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                        .pointerInput(totalDuration, isPlaying) {
                            detectTapGestures(
                                onTap = { controlsVisible = !controlsVisible },
                                onDoubleTap = { point ->
                                    when {
                                        point.x < size.width / 3f ->
                                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                        point.x > size.width * 2f / 3f ->
                                            exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                                        else -> if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    }
                                    controlsVisible = true
                                },
                            )
                        },
                )
                if (playLoading) {
                    Text(
                        "正在获取播放地址…",
                        modifier = Modifier.align(Alignment.Center)
                            .background(Color(0x99000000)).padding(horizontal = 12.dp, vertical = 8.dp),
                        color = Color.White,
                    )
                }
                if (controlsVisible) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(Color(0x99000000), Color.Transparent, Color(0xAA000000)),
                                ),
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            BackNavigationIcon(onClick = onBack)
                            Text(
                                detail?.title.orEmpty().ifBlank { "视频播放" },
                                color = Color.White,
                                style = MiuixTheme.textStyles.body1,
                                maxLines = 1,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            Button(
                                onClick = {
                                    val parts = detail?.parts.orEmpty()
                                    val index = parts.indexOfFirst { it.cid == selectedCid }
                                    if (index > 0) detail?.let { loadStream(it, parts[index - 1].cid) }
                                },
                                enabled = detail?.parts?.size?.let { it > 1 } == true,
                            ) { Text("上一P") }
                            Button(onClick = {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            }) { Text("↶ 10秒") }
                            Button(onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                controlsVisible = true
                            }) { Text(if (isPlaying) "暂停" else "播放") }
                            Button(onClick = {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                            }) { Text("10秒 ↷") }
                            Button(
                                onClick = {
                                    val parts = detail?.parts.orEmpty()
                                    val index = parts.indexOfFirst { it.cid == selectedCid }
                                    if (index >= 0 && index < parts.lastIndex) detail?.let { loadStream(it, parts[index + 1].cid) }
                                },
                                enabled = detail?.parts?.size?.let { it > 1 } == true,
                            ) { Text("下一P") }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Canvas(
                                modifier = Modifier.fillMaxWidth().height(4.dp)
                                    .pointerInput(totalDuration) {
                                        detectTapGestures { point ->
                                            if (totalDuration > 0L && size.width > 0) {
                                                exoPlayer.seekTo((point.x / size.width * totalDuration).toLong())
                                            }
                                        }
                                    },
                            ) {
                                drawRect(Color(0x66FFFFFF))
                                val fraction = if (totalDuration > 0L) {
                                    (currentPosition.toFloat() / totalDuration).coerceIn(0f, 1f)
                                } else 0f
                                drawRect(Color(0xFF00A1D6), size = androidx.compose.ui.geometry.Size(size.width * fraction, size.height))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    "${formatPlayerTime(currentPosition)} / ${formatPlayerTime(totalDuration)}",
                                    color = Color.White,
                                    style = MiuixTheme.textStyles.body2,
                                )
                                Text("倍速 1.0×", color = Color.White, style = MiuixTheme.textStyles.body2)
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (loading) {
                    Text("正在加载视频信息…")
                } else if (error != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("视频信息加载失败", style = MiuixTheme.textStyles.title3)
                            Text(error.orEmpty(), style = MiuixTheme.textStyles.body2)
                            Button(onClick = {
                                scope.launch {
                                    loading = true
                                    error = null
                                    try {
                                        val video = repository.load(aid, bvid)
                                        detail = video
                                        val cid = video.parts.firstOrNull()?.cid ?: video.cid
                                        if (cid > 0L) loadStream(video, cid)
                                    } catch (e: Exception) {
                                        error = e.message ?: "加载失败"
                                    } finally {
                                        loading = false
                                    }
                                }
                            }) { Text("重试") }
                        }
                    }
                }
                if (playLoading) Text("正在获取播放地址…", style = MiuixTheme.textStyles.body2)
                if (playError != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("暂时无法播放", style = MiuixTheme.textStyles.title3)
                            Text(playError.orEmpty(), style = MiuixTheme.textStyles.body2)
                            detail?.let { video ->
                                Button(onClick = { loadStream(video, selectedCid.takeIf { it > 0L } ?: video.cid) }) { Text("重试播放") }
                            }
                        }
                    }
                }
                detail?.let { video ->
                    Text(video.title, style = MiuixTheme.textStyles.title2)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = video.ownerFace,
                            contentDescription = "UP 主头像",
                            modifier = Modifier.size(48.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(video.owner, style = MiuixTheme.textStyles.body1)
                            Text("播放 ${video.views} · 点赞 ${video.likes}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                    }
                    Text("投币 ${video.coins} · 收藏 ${video.favorites}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Text("简介", style = MiuixTheme.textStyles.title3)
                    Text(
                        video.description,
                        style = MiuixTheme.textStyles.body2,
                        maxLines = if (expandedDescription) Int.MAX_VALUE else 4,
                    )
                    if (video.description.length > 120) {
                        Button(onClick = { expandedDescription = !expandedDescription }) {
                            Text(if (expandedDescription) "收起" else "展开")
                        }
                    }
                    if (video.parts.size > 1) {
                        Text("选集", style = MiuixTheme.textStyles.title3)
                    }
                }
            }
        }

        detail?.parts?.let { parts ->
            if (parts.size > 1) {
                items(parts, key = { it.cid }) { part ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            detail?.let { loadStream(it, part.cid) }
                        }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "P${part.page}  ${part.title}",
                            modifier = Modifier.weight(1f),
                            style = MiuixTheme.textStyles.body1,
                        )
                        if (selectedCid == part.cid) Text("正在播放", color = MiuixTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private fun formatPlayerTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}
