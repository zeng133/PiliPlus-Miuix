package com.example.piliplus.nativeapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.PlaySource
import com.example.piliplus.nativeapp.data.repository.VideoDetail
import com.example.piliplus.nativeapp.data.repository.VideoDetailRepository
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NativeVideoDetailScreen(aid: Long, bvid: String, onBack: () -> Unit) {
    val repository = remember { VideoDetailRepository() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) { context.findPiliPlusActivity() }

    var detail by remember(aid, bvid) { mutableStateOf<VideoDetail?>(null) }
    var playSource by remember(aid, bvid) { mutableStateOf<PlaySource?>(null) }
    var selectedCid by remember(aid, bvid) { mutableLongStateOf(0L) }
    var selectedQuality by remember(aid, bvid) { mutableIntStateOf(80) }
    var selectedAudioQuality by remember(aid, bvid) { mutableStateOf<Int?>(null) }

    var loading by remember(aid, bvid) { mutableStateOf(true) }
    var playLoading by remember(aid, bvid) { mutableStateOf(false) }
    var error by remember(aid, bvid) { mutableStateOf<String?>(null) }
    var playError by remember(aid, bvid) { mutableStateOf<String?>(null) }
    var expandedDescription by remember(aid, bvid) { mutableStateOf(false) }
    var selectedDetailTab by remember(aid, bvid) { mutableIntStateOf(0) }

    var playerReady by remember(aid, bvid) { mutableStateOf(false) }
    var playerPlaying by remember(aid, bvid) { mutableStateOf(false) }
    var playerBuffering by remember(aid, bvid) { mutableStateOf(false) }
    var playerError by remember(aid, bvid) { mutableStateOf<String?>(null) }
    var playerPositionMs by remember(aid, bvid) { mutableLongStateOf(0L) }
    var playerDurationMs by remember(aid, bvid) { mutableLongStateOf(0L) }
    var playerSpeed by remember(aid, bvid) { mutableStateOf(1.0) }

    BackHandler { onBack() }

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
        playerBuffering = true
        playerPlaying = false
        playerPositionMs = 0L
        playerDurationMs = 0L
        activity?.sendPlayerCommand("pause")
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

                val partIndex = video.parts.indexOfFirst { it.cid == cid }.coerceAtLeast(0)
                val payload: Map<String, Any?> = mapOf(
                    "title" to video.title,
                    "owner" to video.owner,
                    "cid" to cid,
                    "videoUrls" to loaded.videoUrls,
                    "audioUrls" to loaded.audioUrls,
                    "qualityLabel" to loaded.qualityLabel,
                    "audioLabel" to loaded.audioQualityLabel.ifBlank { "音轨" },
                    "qualities" to loaded.availableQualities.map {
                        mapOf("id" to it.id, "label" to it.label)
                    },
                    "audios" to loaded.availableAudio.map {
                        mapOf("id" to it.id, "label" to it.label)
                    },
                    "parts" to video.parts.map {
                        mapOf("cid" to it.cid, "page" to it.page, "title" to it.title)
                    },
                    "partIndex" to partIndex,
                    "partCount" to video.parts.size.coerceAtLeast(1),
                    "logEnabled" to AppFileLogger.isEnabled(),
                )
                AppFileLogger.log(
                    "INFO",
                    "VideoDetail",
                    "Sending player source: bvid=${video.bvid}, cid=$cid, qn=${loaded.quality}, videoUrls=${loaded.videoUrls.size}, audioUrls=${loaded.audioUrls.size}",
                )
                activity?.sendPlayerCommand("setSource", payload)
            } catch (exception: Exception) {
                playError = exception.message ?: "获取播放地址失败"
                playerBuffering = false
                AppFileLogger.log(
                    "ERROR",
                    "VideoDetail",
                    "Playurl request failed: ${exception.stackTraceToString()}",
                )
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
            AppFileLogger.log(
                "ERROR",
                "VideoDetail",
                "Video detail request failed: ${exception.stackTraceToString()}",
            )
        } finally {
            loading = false
        }
    }

    // Keep the channel listener attached for the life of this destination only.
    // Changing the selected part, quality or audio track must not dispose the
    // listener and send "stop" while a new media source is being opened.
    val latestPlayerEvent = rememberUpdatedState(
        newValue = { name: String, args: Map<String, Any?> ->
            when (name) {
                "ready" -> playerReady = true
                "opened" -> {
                    playerBuffering = false
                    playerError = null
                }
                "playing" -> {
                    playerPlaying = args["value"] == true
                    if (playerPlaying) playerBuffering = false
                }
                "buffering" -> playerBuffering = args["value"] == true
                "position" -> playerPositionMs = (args["value"] as? Number)?.toLong() ?: playerPositionMs
                "duration" -> playerDurationMs = (args["value"] as? Number)?.toLong() ?: playerDurationMs
                "error" -> {
                    playerError = args["message"]?.toString()?.takeIf { it.isNotBlank() }
                    playerBuffering = false
                }
            }
        },
    )

    DisposableEffect(activity) {
        activity?.onFlutterPlayerEvent = { name, args ->
            latestPlayerEvent.value(name, args)
        }
        onDispose {
            activity?.onFlutterPlayerEvent = null
            activity?.sendPlayerCommand("stop")
        }
    }

    val video = detail
    val parts = video?.parts.orEmpty()
    val partIndex = parts.indexOfFirst { it.cid == selectedCid }.let { if (it < 0) 0 else it }
    val progress = if (playerDurationMs > 0L) {
        (playerPositionMs.toFloat() / playerDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "player") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black),
            ) {
                FlutterPlayerHost(Modifier.fillMaxSize())

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.58f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f),
                                ),
                            ),
                        )
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = MiuixIcons.Light.Back,
                                contentDescription = "返回",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Text(
                            video?.title ?: "视频播放",
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            color = Color.White,
                            style = MiuixTheme.textStyles.body1,
                        )
                        if (parts.isNotEmpty()) {
                            Text(
                                "P ${partIndex + 1}/${parts.size}",
                                color = Color.White,
                                style = MiuixTheme.textStyles.body2,
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                                .pointerInput(playerDurationMs) {
                                    detectTapGestures { offset ->
                                        if (playerDurationMs > 0L && size.width > 0) {
                                            val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                                            val target = (playerDurationMs * fraction).toLong()
                                            activity?.sendPlayerCommand(
                                                "seek",
                                                mapOf("positionMs" to target),
                                            )
                                            playerPositionMs = target
                                        }
                                    }
                                },
                        ) {
                            Box(
                                Modifier
                                    .align(Alignment.CenterStart)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.36f)),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.CenterStart)
                                    .width(maxWidth * progress)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.primary),
                            )
                            Box(
                                Modifier
                                    .align(Alignment.CenterStart)
                                    .offset(x = maxWidth * progress - 5.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MiuixTheme.colorScheme.primary),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PlayerActionChip(
                                label = if (playerPlaying) "暂停" else "播放",
                                onClick = {
                                    activity?.sendPlayerCommand(if (playerPlaying) "pause" else "play")
                                },
                            )
                            Text(
                                "${formatPlayerTime(playerPositionMs)} / ${formatPlayerTime(playerDurationMs)}",
                                modifier = Modifier.weight(1f),
                                color = Color.White,
                                style = MiuixTheme.textStyles.body2,
                            )
                            PlayerActionChip(
                                label = "上一P",
                                enabled = partIndex > 0,
                                onClick = {
                                    if (video != null && partIndex > 0) {
                                        loadStream(video, parts[partIndex - 1].cid)
                                    }
                                },
                            )
                            PlayerActionChip(
                                label = "下一P",
                                enabled = partIndex + 1 < parts.size,
                                onClick = {
                                    if (video != null && partIndex + 1 < parts.size) {
                                        loadStream(video, parts[partIndex + 1].cid)
                                    }
                                },
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PlayerActionChip(
                                label = playSource?.qualityLabel ?: "画质",
                                enabled = playSource?.availableQualities?.isNotEmpty() == true,
                                onClick = {
                                    val options = playSource?.availableQualities.orEmpty()
                                    val current = options.indexOfFirst { it.id == selectedQuality }
                                    if (video != null && options.isNotEmpty()) {
                                        val next = options[(current + 1).mod(options.size)]
                                        loadStream(video, selectedCid, next.id, selectedAudioQuality)
                                    }
                                },
                            )
                            PlayerActionChip(
                                label = playSource?.audioQualityLabel?.ifBlank { "音轨" } ?: "音轨",
                                enabled = playSource?.availableAudio?.isNotEmpty() == true,
                                onClick = {
                                    val options = playSource?.availableAudio.orEmpty()
                                    val current = options.indexOfFirst { it.id == selectedAudioQuality }
                                    if (video != null && options.isNotEmpty()) {
                                        val next = options[(current + 1).mod(options.size)]
                                        loadStream(video, selectedCid, selectedQuality, next.id)
                                    }
                                },
                            )
                            PlayerActionChip(
                                label = "${playerSpeed}×",
                                onClick = {
                                    val speeds = listOf(0.75, 1.0, 1.25, 1.5, 2.0, 2.5, 3.0)
                                    val current = speeds.indexOf(playerSpeed)
                                    playerSpeed = speeds[(current + 1).mod(speeds.size)]
                                    activity?.sendPlayerCommand(
                                        "speed",
                                        mapOf("speed" to playerSpeed),
                                    )
                                },
                            )
                        }
                    }
                }

                if (playerBuffering || (playLoading && !playerReady)) {
                    Text(
                        if (playLoading) "正在获取播放地址…" else "正在缓冲…",
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        color = Color.White,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
                playerError?.let { message ->
                    Text(
                        message,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(20.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.Black.copy(alpha = 0.78f))
                            .padding(12.dp),
                        color = Color.White,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
        }

        item(key = "video_info") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (loading) {
                    Text("正在加载视频信息…", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                } else if (error != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("视频信息加载失败", style = MiuixTheme.textStyles.title3)
                            Text(error.orEmpty(), style = MiuixTheme.textStyles.body2)
                            PlayerActionChip(
                                label = "重试",
                                onClick = {
                                    scope.launch {
                                        loading = true
                                        error = null
                                        try {
                                            val loaded = repository.load(aid, bvid)
                                            detail = loaded
                                            val cid = loaded.parts.firstOrNull()?.cid ?: loaded.cid
                                            if (cid > 0L) loadStream(loaded, cid)
                                        } catch (exception: Exception) {
                                            error = exception.message ?: "加载失败"
                                        } finally {
                                            loading = false
                                        }
                                    }
                                },
                            )
                        }
                    }
                }

                video?.let { item ->
                    Text(item.title, style = MiuixTheme.textStyles.title2)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AsyncImage(
                            model = item.ownerFace,
                            contentDescription = "UP 主头像",
                            modifier = Modifier.size(46.dp).clip(CircleShape),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(item.owner, style = MiuixTheme.textStyles.body1)
                            Text(
                                "播放 ${item.views} · 点赞 ${item.likes}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    Text(
                        "投币 ${item.coins} · 收藏 ${item.favorites}",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        if (parts.size > 1) {
            item(key = "detail_tabs") {
                TabRow(
                    tabs = listOf("简介", "选集"),
                    selectedTabIndex = selectedDetailTab,
                    onTabSelected = { selectedDetailTab = it },
                    modifier = Modifier.fillMaxWidth(),
                    colors = TabRowDefaults.tabRowColors(
                        backgroundColor = MiuixTheme.colorScheme.surface,
                        contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        selectedBackgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                        selectedContentColor = MiuixTheme.colorScheme.onBackground,
                    ),
                )
            }
        }

        if (selectedDetailTab == 0) {
            item(key = "video_description") {
                video?.let { item ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("简介", style = MiuixTheme.textStyles.title3)
                            Text(
                                item.description.ifBlank { "暂无简介" },
                                style = MiuixTheme.textStyles.body2,
                                maxLines = if (expandedDescription) Int.MAX_VALUE else 5,
                            )
                            if (item.description.length > 120) {
                                Text(
                                    if (expandedDescription) "收起" else "展开",
                                    modifier = Modifier.clickable {
                                        expandedDescription = !expandedDescription
                                    },
                                    color = MiuixTheme.colorScheme.primary,
                                    style = MiuixTheme.textStyles.body2,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            items(parts, key = { it.cid }) { part ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { video?.let { loadStream(it, part.cid) } }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "P${part.page}",
                        color = MiuixTheme.colorScheme.primary,
                        style = MiuixTheme.textStyles.body1,
                    )
                    Text(
                        part.title,
                        modifier = Modifier.weight(1f),
                        style = MiuixTheme.textStyles.body1,
                        maxLines = 2,
                    )
                    if (selectedCid == part.cid) {
                        Text(
                            "正在播放",
                            color = MiuixTheme.colorScheme.primary,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                }
            }
        }

        item(key = "bottom_spacer") {
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PlayerActionChip(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.clickable(enabled = enabled, onClick = onClick),
        cornerRadius = 9.dp,
        showIndication = enabled,
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.38f),
            style = MiuixTheme.textStyles.body2,
            maxLines = 1,
        )
    }
}

private fun formatPlayerTime(milliseconds: Long): String {
    val seconds = (milliseconds.coerceAtLeast(0L) / 1000L).toInt()
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val remainder = seconds % 60
    return if (hours > 0) {
        "${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${remainder.toString().padStart(2, '0')}"
    } else {
        "${minutes.toString().padStart(2, '0')}:${remainder.toString().padStart(2, '0')}"
    }
}
