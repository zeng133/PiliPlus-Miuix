package com.example.piliplus.nativeapp

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.PlaySource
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
    val repository = remember { VideoDetailRepository() }
    val scope = rememberCoroutineScope()

    var detail by remember(aid, bvid) { mutableStateOf<VideoDetail?>(null) }
    var playSource by remember(aid, bvid) { mutableStateOf<PlaySource?>(null) }
    var selectedCid by remember(aid, bvid) { mutableLongStateOf(0L) }
    var selectedQuality by remember(aid, bvid) { mutableIntStateOf(80) }
    var selectedAudioQuality by remember(aid, bvid) { mutableStateOf<Int?>(null) }
    var playRequestId by remember(aid, bvid) { mutableLongStateOf(0L) }

    var loading by remember(aid, bvid) { mutableStateOf(true) }
    var playLoading by remember(aid, bvid) { mutableStateOf(false) }
    var error by remember(aid, bvid) { mutableStateOf<String?>(null) }
    var playError by remember(aid, bvid) { mutableStateOf<String?>(null) }
    var playback by remember(aid, bvid) { mutableStateOf(NativeMpvPlaybackState()) }
    var expandedDescription by remember { mutableStateOf(false) }
    var controlsVisible by remember { mutableStateOf(true) }
    var speedIndex by remember { mutableIntStateOf(1) }
    var mpvView by remember { mutableStateOf<NativeMpvSurfaceView?>(null) }

    val playbackSpeeds = listOf(0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0)

    fun loadStream(
        video: VideoDetail,
        cid: Long,
        quality: Int = selectedQuality,
        audioQuality: Int? = selectedAudioQuality,
    ) {
        selectedCid = cid
        selectedQuality = quality
        playLoading = true
        playError = null
        playSource = null
        playRequestId += 1L
        mpvView?.pause()
        scope.launch {
            try {
                val loaded = repository.loadPlaySource(
                    aid = video.aid,
                    cid = cid,
                    bvid = video.bvid,
                    quality = quality,
                    audioQuality = audioQuality,
                )
                playSource = loaded
                selectedQuality = loaded.quality
                selectedAudioQuality = loaded.audioQuality
                playError = null
                controlsVisible = true
            } catch (exception: Exception) {
                playError = exception.message ?: "获取播放地址失败"
            } finally {
                playLoading = false
            }
        }
    }

    LaunchedEffect(aid, bvid) {
        loading = true
        error = null
        detail = null
        playSource = null
        try {
            val video = repository.load(aid, bvid)
            detail = video
            val cid = video.parts.firstOrNull()?.cid?.takeIf { it > 0L } ?: video.cid
            if (cid > 0L) loadStream(video, cid)
        } catch (exception: Exception) {
            error = exception.message ?: "视频详情加载失败"
        } finally {
            loading = false
        }
    }

    LaunchedEffect(controlsVisible, playback.isPlaying) {
        if (controlsVisible && playback.isPlaying) {
            delay(3500)
            controlsVisible = false
        }
    }

    fun cycleQuality() {
        val source = playSource ?: return
        val options = source.availableQualities.sortedByDescending { it.id }
        if (options.isEmpty()) return
        val currentIndex = options.indexOfFirst { it.id == source.quality }.coerceAtLeast(0)
        val next = options[(currentIndex + 1) % options.size]
        detail?.let { loadStream(it, selectedCid, next.id, selectedAudioQuality) }
    }

    fun cycleAudio() {
        val source = playSource ?: return
        val options = source.availableAudio
        if (options.isEmpty()) return
        val currentIndex = options.indexOfFirst { it.id == source.audioQuality }
        val next = options[(currentIndex + 1).mod(options.size)]
        detail?.let { loadStream(it, selectedCid, selectedQuality, next.id) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black),
            ) {
                AndroidView(
                    factory = { viewContext ->
                        NativeMpvSurfaceView(viewContext).also { view ->
                            mpvView = view
                            view.onPlaybackState = { state -> playback = state }
                        }
                    },
                    update = { view ->
                        mpvView = view
                        view.onPlaybackState = { state -> playback = state }
                        playSource?.let { source ->
                            view.setSource(
                                requestId = playRequestId,
                                videoStreamUrls = source.videoUrls,
                                audioStreamUrls = source.audioUrls,
                            )
                        }
                    },
                    onRelease = { view ->
                        view.release()
                        if (mpvView === view) mpvView = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .pointerInput(playback.durationMs, playback.positionMs, playback.isPlaying) {
                            detectTapGestures(
                                onTap = { controlsVisible = !controlsVisible },
                                onDoubleTap = { point ->
                                    when {
                                        point.x < size.width / 3f ->
                                            mpvView?.seekTo((playback.positionMs - 10_000L).coerceAtLeast(0L))
                                        point.x > size.width * 2f / 3f ->
                                            mpvView?.seekTo(playback.positionMs + 10_000L)
                                        else -> mpvView?.togglePlayback()
                                    }
                                    controlsVisible = true
                                },
                            )
                        },
                )

                if (playLoading || playback.isBuffering) {
                    Text(
                        if (playLoading) "正在获取播放地址…" else "正在缓冲…",
                        modifier = Modifier
                            .align(Alignment.Center)
                            .background(Color(0x99000000))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        color = Color.White,
                    )
                }

                if (controlsVisible) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                androidx.compose.ui.graphics.Brush.verticalGradient(
                                    listOf(Color(0x99000000), Color.Transparent, Color(0xCC000000)),
                                ),
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        // Original PLPlayer-style top bar: back, title and uploader.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            PlayerOverlayControl("‹", onClick = onBack, large = false)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    detail?.title ?: "视频播放",
                                    color = Color.White,
                                    style = MiuixTheme.textStyles.body1,
                                    maxLines = 1,
                                )
                                Text(
                                    detail?.owner.orEmpty(),
                                    color = Color(0xCCFFFFFF),
                                    style = MiuixTheme.textStyles.body2,
                                    maxLines = 1,
                                )
                            }
                            PlayerOverlayChip(
                                "P ${detail?.parts?.indexOfFirst { it.cid == selectedCid }?.plus(1)?.coerceAtLeast(1) ?: 1}/${detail?.parts?.size ?: 1}",
                                onClick = { controlsVisible = true },
                            )
                        }

                        // Center transport controls with ten-second seeking.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            PlayerOverlayChip(
                                "↶ 10",
                                onClick = {
                                    mpvView?.seekTo((playback.positionMs - 10_000L).coerceAtLeast(0L))
                                    controlsVisible = true
                                },
                            )
                            Spacer(Modifier.size(22.dp))
                            PlayerOverlayControl(
                                if (playback.isPlaying) "Ⅱ" else "▶",
                                onClick = { mpvView?.togglePlayback(); controlsVisible = true },
                                large = true,
                            )
                            Spacer(Modifier.size(22.dp))
                            PlayerOverlayChip(
                                "10 ↷",
                                onClick = {
                                    mpvView?.seekTo((playback.positionMs + 10_000L).coerceAtMost(playback.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE))
                                    controlsVisible = true
                                },
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(12.dp)
                                    .pointerInput(playback.durationMs) {
                                        detectTapGestures { point ->
                                            if (playback.durationMs > 0L && size.width > 0) {
                                                val target = (point.x / size.width * playback.durationMs).toLong()
                                                mpvView?.seekTo(target)
                                                controlsVisible = true
                                            }
                                        }
                                    },
                            ) {
                                val fraction = if (playback.durationMs > 0L) {
                                    (playback.positionMs.toFloat() / playback.durationMs).coerceIn(0f, 1f)
                                } else 0f
                                val barHeight = 3.dp.toPx()
                                val top = (size.height - barHeight) / 2f
                                drawRect(Color(0x66FFFFFF), topLeft = androidx.compose.ui.geometry.Offset(0f, top), size = androidx.compose.ui.geometry.Size(size.width, barHeight))
                                drawRect(Color(0xFF00A1D6), topLeft = androidx.compose.ui.geometry.Offset(0f, top), size = androidx.compose.ui.geometry.Size(size.width * fraction, barHeight))
                                drawCircle(Color(0xFF00A1D6), radius = 4.dp.toPx(), center = androidx.compose.ui.geometry.Offset(size.width * fraction, size.height / 2f))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${formatPlayerTime(playback.positionMs)} / ${formatPlayerTime(playback.durationMs)}",
                                    color = Color.White,
                                    style = MiuixTheme.textStyles.body2,
                                )
                                Spacer(Modifier.weight(1f))
                                PlayerOverlayChip(
                                    playSource?.qualityLabel ?: "画质",
                                    onClick = { cycleQuality() },
                                    enabled = playSource?.availableQualities?.isNotEmpty() == true && !playLoading,
                                    selected = true,
                                )
                                Spacer(Modifier.size(6.dp))
                                PlayerOverlayChip(
                                    playSource?.audioQualityLabel?.ifBlank { "音轨" } ?: "音轨",
                                    onClick = { cycleAudio() },
                                    enabled = playSource?.availableAudio?.isNotEmpty() == true && !playLoading,
                                )
                                Spacer(Modifier.size(6.dp))
                                PlayerOverlayChip(
                                    "${"%.2f".format(playback.speed).trimEnd('0').trimEnd('.')}×",
                                    onClick = {
                                        speedIndex = (speedIndex + 1) % playbackSpeeds.size
                                        mpvView?.setPlaybackSpeed(playbackSpeeds[speedIndex])
                                        controlsVisible = true
                                    },
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                val parts = detail?.parts.orEmpty()
                                val currentIndex = parts.indexOfFirst { it.cid == selectedCid }
                                PlayerOverlayChip(
                                    "上一P",
                                    onClick = {
                                        if (currentIndex > 0) detail?.let { loadStream(it, parts[currentIndex - 1].cid) }
                                    },
                                    enabled = currentIndex > 0,
                                )
                                Spacer(Modifier.size(6.dp))
                                PlayerOverlayChip(
                                    "下一P",
                                    onClick = {
                                        if (currentIndex >= 0 && currentIndex < parts.lastIndex) detail?.let { loadStream(it, parts[currentIndex + 1].cid) }
                                    },
                                    enabled = currentIndex >= 0 && currentIndex < parts.lastIndex,
                                )
                                Spacer(Modifier.weight(1f))
                                PlayerOverlayChip(
                                    "重试",
                                    onClick = {
                                        detail?.let { refreshPlayback(it, selectedCid, selectedQuality, selectedAudioQuality, ::loadStream) }
                                    },
                                    enabled = detail != null && !playLoading,
                                )
                            }
                        }
                    }
                }

                if (playError != null || playback.error != null) {
                    Text(
                        playError ?: playback.error.orEmpty(),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(12.dp)
                            .background(Color(0xCC000000))
                            .padding(10.dp),
                        color = Color.White,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (loading) {
                    Text("正在加载视频信息…")
                } else if (error != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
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
                                    } catch (exception: Exception) {
                                        error = exception.message ?: "加载失败"
                                    } finally {
                                        loading = false
                                    }
                                }
                            }) { Text("重试") }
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
                            modifier = Modifier.size(48.dp).clip(CircleShape),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(video.owner, style = MiuixTheme.textStyles.body1)
                            Text(
                                "播放 ${video.views} · 点赞 ${video.likes}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    Text(
                        "投币 ${video.coins} · 收藏 ${video.favorites}",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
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
                    if (video.parts.size > 1) Text("选集", style = MiuixTheme.textStyles.title3)
                }
            }
        }

        detail?.parts?.let { parts ->
            if (parts.size > 1) {
                items(parts, key = { it.cid }) { part ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { detail?.let { loadStream(it, part.cid) } }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "P${part.page}  ${part.title}",
                            modifier = Modifier.weight(1f),
                            style = MiuixTheme.textStyles.body1,
                        )
                        if (selectedCid == part.cid) {
                            Text("正在播放", color = MiuixTheme.colorScheme.primary)
                        }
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

private fun refreshPlayback(
    video: VideoDetail?,
    cid: Long,
    quality: Int,
    audioQuality: Int?,
    reload: (VideoDetail, Long, Int, Int?) -> Unit,
) {
    if (video != null && cid > 0L) reload(video, cid, quality, audioQuality)
}


@Composable
private fun PlayerOverlayControl(
    label: String,
    onClick: () -> Unit,
    large: Boolean = false,
) {
    Box(
        modifier = Modifier
            .size(if (large) 56.dp else 38.dp)
            .clip(CircleShape)
            .background(if (large) Color(0x99000000) else Color(0x77000000))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = Color.White,
            style = if (large) MiuixTheme.textStyles.title1 else MiuixTheme.textStyles.title3,
        )
    }
}

@Composable
private fun PlayerOverlayChip(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                when {
                    !enabled -> Color(0x33000000)
                    selected -> Color(0xAA00A1D6)
                    else -> Color(0x77000000)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (enabled) Color.White else Color(0x88FFFFFF),
            style = MiuixTheme.textStyles.body2,
            maxLines = 1,
        )
    }
}
