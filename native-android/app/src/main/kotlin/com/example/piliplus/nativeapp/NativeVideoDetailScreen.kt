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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.PlaySource
import com.example.piliplus.nativeapp.data.repository.RelatedVideo
import com.example.piliplus.nativeapp.data.repository.VideoDetail
import com.example.piliplus.nativeapp.data.repository.VideoDetailRepository
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun NativeVideoDetailScreen(
    aid: Long,
    bvid: String,
    onBack: () -> Unit,
    onHome: () -> Unit,
) {
    val repository = remember { VideoDetailRepository() }
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) { context.findPiliPlusActivity() }

    var detail by remember(aid, bvid) { mutableStateOf<VideoDetail?>(null) }
    var relatedVideos by remember(aid, bvid) { mutableStateOf<List<RelatedVideo>>(emptyList()) }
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
    var playerPositionMs by remember(aid, bvid) { mutableLongStateOf(0L) }
    var playerDurationMs by remember(aid, bvid) { mutableLongStateOf(0L) }
    var playerSpeed by remember(aid, bvid) { mutableStateOf(1.0) }
    var playerError by remember(aid, bvid) { mutableStateOf<String?>(null) }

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
        playerError = null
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
                    "videoCodec" to loaded.videoCodec.orEmpty(),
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
                    "Sending player source: bvid=${video.bvid}, cid=$cid, qn=${loaded.quality}, codec=${loaded.videoCodec}, videoUrls=${loaded.videoUrls.size}, audioUrls=${loaded.audioUrls.size}",
                )
                activity?.sendPlayerCommand("setSource", payload)
            } catch (exception: Exception) {
                playError = exception.message ?: "获取播放地址失败"
                playerError = playError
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

    LaunchedEffect(bvid) {
        relatedVideos = try {
            repository.loadRelated(bvid)
        } catch (exception: Exception) {
            AppFileLogger.log(
                "WARN",
                "VideoDetail",
                "Related videos request failed: ${exception.message}",
            )
            emptyList()
        }
    }

    // The callback is updated without disposing/re-registering the listener.
    // Selecting another quality/part must never send stop to the active player.
    val latestPlayerEvent = rememberUpdatedState(
        newValue = { name: String, args: Map<String, Any?> ->
            when (name) {
                "ready" -> playerReady = true
                "opened" -> {
                    playerBuffering = false
                    playerError = null
                    playerDurationMs = playSource?.durationMs ?: playerDurationMs
                }
                "playing" -> {
                    playerPlaying = args["value"] == true
                    if (playerPlaying) playerBuffering = false
                }
                "buffering" -> playerBuffering = args["value"] == true
                "position" -> playerPositionMs =
                    (args["value"] as? Number)?.toLong() ?: playerPositionMs
                "duration" -> playerDurationMs =
                    (args["value"] as? Number)?.toLong() ?: playerDurationMs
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
    val partIndex = parts.indexOfFirst { it.cid == selectedCid }
        .let { if (it < 0) 0 else it }
    val progress = if (playerDurationMs > 0L) {
        (playerPositionMs.toFloat() / playerDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    // Match original VideoHeader/ExtendedNestedScrollView behaviour:
    // the player starts at 16:9, collapses to a 56dp pinned header while the
    // intro/comments list scrolls, and expands again when scrolling back up.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val maxPlayerHeight = maxWidth * (9f / 16f)
        val maxPlayerHeightPx = with(density) { maxPlayerHeight.toPx() }
        val minPlayerHeightPx = with(density) { 56.dp.toPx() }
        var playerHeaderHeightPx by remember(aid, bvid, maxPlayerHeightPx) {
            mutableFloatStateOf(maxPlayerHeightPx)
        }
        val headerScrollConnection = remember(maxPlayerHeightPx, minPlayerHeightPx) {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (available.y >= 0f) return Offset.Zero
                    val oldHeight = playerHeaderHeightPx
                    val newHeight = (oldHeight + available.y)
                        .coerceIn(minPlayerHeightPx, maxPlayerHeightPx)
                    playerHeaderHeightPx = newHeight
                    return Offset(0f, newHeight - oldHeight)
                }

                override fun onPostScroll(
                    consumed: Offset,
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    if (available.y <= 0f) return Offset.Zero
                    val oldHeight = playerHeaderHeightPx
                    val newHeight = (oldHeight + available.y)
                        .coerceIn(minPlayerHeightPx, maxPlayerHeightPx)
                    playerHeaderHeightPx = newHeight
                    return Offset(0f, newHeight - oldHeight)
                }
            }
        }
        val playerHeaderHeight = with(density) { playerHeaderHeightPx.toDp() }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.surface)
                .nestedScroll(headerScrollConnection),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // Keep the AndroidView/FlutterFragment mounted in this stable
            // header; it is resized but never recycled by LazyColumn.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(playerHeaderHeight)
                    .background(Color.Black),
            ) {
            FlutterPlayerHost(Modifier.fillMaxSize())

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.44f),
                                Color.Transparent,
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.40f),
                            ),
                        ),
                    )
                    .padding(horizontal = 10.dp, vertical = 4.dp),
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
                            modifier = Modifier.size(25.dp),
                        )
                    }
                    Text(
                        "⌂",
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onHome)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        color = Color.White,
                        style = MiuixTheme.textStyles.title2,
                    )
                    Spacer(Modifier.weight(1f))
                    if (parts.isNotEmpty()) {
                        Text(
                            "P ${partIndex + 1}/${parts.size}",
                            color = Color.White,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (playerBuffering || playLoading) {
                        Text(
                            if (playLoading) "正在获取播放地址…" else "正在缓冲…",
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            color = Color.White,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                    if (playerError != null) {
                        Text(
                            playerError.orEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 8.dp),
                            color = Color.White,
                            maxLines = 2,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                }
            }

            // Original PiliPlus keeps the manual-play affordance at the
            // lower-right corner of the video, not in the top toolbar.
            Card(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 18.dp, bottom = 22.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        activity?.sendPlayerCommand(if (playerPlaying) "pause" else "play")
                    },
                cornerRadius = 12.dp,
                colors = CardDefaults.defaultColors(
                    color = Color.White.copy(alpha = 0.72f),
                    contentColor = Color.Black,
                ),
            ) {
                Text(
                    if (playerPlaying) "Ⅱ" else "▶",
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    color = Color.Black,
                    style = MiuixTheme.textStyles.title2,
                )
            }

            // A subtle seek rail, kept within the player viewport like PLPlayer.
            BoxWithConstraints(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(8.dp)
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
                        .height(2.dp)
                        .background(Color.White.copy(alpha = 0.38f)),
                )
                Box(
                    Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .background(MiuixTheme.colorScheme.primary),
                )
            }
        }

        // Original PiliPlus detail tabs sit directly under the fixed player.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(start = 10.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TabRow(
                tabs = listOf("简介", "评论 ${video?.replyCount?.let(::formatVideoCount) ?: "0"}"),
                selectedTabIndex = selectedDetailTab,
                onTabSelected = { selectedDetailTab = it },
                modifier = Modifier.weight(1f),
                colors = TabRowDefaults.tabRowColors(
                    backgroundColor = MiuixTheme.colorScheme.surface,
                    contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    selectedBackgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                    selectedContentColor = MiuixTheme.colorScheme.onBackground,
                ),
            )
            Text(
                "发弹幕",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
            Text(
                "弹",
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                color = MiuixTheme.colorScheme.onSurface,
                style = MiuixTheme.textStyles.title3,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            if (selectedDetailTab == 0) {
                item(key = "creator") {
                    video?.let { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(11.dp),
                        ) {
                            AsyncImage(
                                model = item.ownerFace,
                                contentDescription = "UP 主头像",
                                modifier = Modifier.size(46.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    item.owner,
                                    style = MiuixTheme.textStyles.body1,
                                    color = MiuixTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                                Text(
                                    listOfNotNull(
                                        item.category.takeIf { it.isNotBlank() },
                                        "播放 ${formatVideoCount(item.views)}",
                                    ).joinToString(" · "),
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                )
                            }
                            Card(
                                cornerRadius = 8.dp,
                                colors = CardDefaults.defaultColors(
                                    color = MiuixTheme.colorScheme.primary,
                                    contentColor = MiuixTheme.colorScheme.surface,
                                ),
                            ) {
                                Text(
                                    "关注",
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                                    color = MiuixTheme.colorScheme.surface,
                                    style = MiuixTheme.textStyles.body1,
                                )
                            }
                        }
                    }
                }

                item(key = "title") {
                    video?.let { item ->
                        Text(
                            item.title,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                            style = MiuixTheme.textStyles.title2,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                }

                item(key = "video_meta") {
                    video?.let { item ->
                        Text(
                            buildString {
                                append("▷ ${formatVideoCount(item.views)}")
                                append("  ·  ")
                                append("▤ ${formatVideoCount(item.replyCount)}")
                                if (item.pubdateSeconds > 0L) {
                                    append("  ·  ")
                                    append(formatVideoDate(item.pubdateSeconds))
                                }
                            },
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }

                item(key = "description") {
                    video?.let { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("简介", style = MiuixTheme.textStyles.title3)
                            Text(
                                item.description.ifBlank { "暂无简介" },
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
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

                item(key = "actions") {
                    video?.let { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 9.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VideoActionItem("赞", "♡", formatVideoCount(item.likes))
                            VideoActionItem("点踩", "♧", "")
                            VideoActionItem("投币", "B", formatVideoCount(item.coins))
                            VideoActionItem("收藏", "☆", formatVideoCount(item.favorites))
                            VideoActionItem("缓存", "↓", "")
                            VideoActionItem("再看", "◷", "")
                            VideoActionItem("分享", "↗", formatVideoCount(item.shareCount))
                        }
                    }
                }

                if (parts.size > 1) {
                    item(key = "parts_panel") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("视频选集", style = MiuixTheme.textStyles.title3)
                                Text(
                                    "共${parts.size}P",
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    style = MiuixTheme.textStyles.body2,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(45.dp)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                parts.forEach { part ->
                                    Card(
                                        modifier = Modifier
                                            .width(132.dp)
                                            .height(40.dp)
                                            .clickable {
                                                video?.let { loadStream(it, part.cid) }
                                            },
                                        cornerRadius = 7.dp,
                                        colors = CardDefaults.defaultColors(
                                            color = if (selectedCid == part.cid) {
                                                MiuixTheme.colorScheme.secondaryContainer
                                            } else {
                                                MiuixTheme.colorScheme.surfaceContainer
                                            },
                                        ),
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp, vertical = 5.dp),
                                            verticalArrangement = Arrangement.Center,
                                        ) {
                                            Text(
                                                "P${part.page} · ${part.title}",
                                                color = if (selectedCid == part.cid) {
                                                    MiuixTheme.colorScheme.primary
                                                } else {
                                                    MiuixTheme.colorScheme.onSurface
                                                },
                                                style = MiuixTheme.textStyles.body2,
                                                maxLines = 2,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (relatedVideos.isNotEmpty()) {
                    item(key = "related_header") {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "相关视频",
                            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 8.dp),
                            style = MiuixTheme.textStyles.title3,
                        )
                    }
                    items(relatedVideos, key = { it.bvid }) { related ->
                        RelatedVideoRow(related)
                    }
                }

            } else {
                item(key = "comments_placeholder") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("评论区", style = MiuixTheme.textStyles.title3)
                        Text(
                            "评论页面正在迁移，当前先保留原版详情页布局。",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            if (loading) {
                item(key = "loading") {
                    Text(
                        "正在加载视频信息…",
                        modifier = Modifier.padding(16.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            error?.let { message ->
                item(key = "detail_error") {
                    Card(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("视频信息加载失败", style = MiuixTheme.textStyles.title3)
                            Text(message, style = MiuixTheme.textStyles.body2)
                        }
                    }
                }
            }
            playError?.let { message ->
                item(key = "play_error") {
                    Card(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("播放地址获取失败", style = MiuixTheme.textStyles.title3)
                            Text(message, style = MiuixTheme.textStyles.body2)
                            Card(
                                modifier = Modifier.clickable {
                                    video?.let {
                                        loadStream(it, selectedCid, selectedQuality, selectedAudioQuality)
                                    }
                                },
                                cornerRadius = 8.dp,
                            ) {
                                Text(
                                    "重新获取",
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
            item(key = "bottom_spacer") { Spacer(Modifier.height(22.dp)) }
        }
        }
    }
}

@Composable
private fun VideoActionItem(
    label: String,
    symbol: String,
    count: String,
) {
    Column(
        modifier = Modifier.width(66.dp).padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(
            symbol,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.title2,
        )
        Text(
            label,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2,
        )
        if (count.isNotBlank()) {
            Text(
                count,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
        }
    }
}

@Composable
private fun RelatedVideoRow(item: RelatedVideo) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(145.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(7.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer),
        ) {
            AsyncImage(
                model = item.cover,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Text(
                formatPlayerTime(item.durationSeconds * 1000L),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                color = Color.White,
                style = MiuixTheme.textStyles.body2,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                item.title,
                style = MiuixTheme.textStyles.body1,
                maxLines = 2,
            )
            Text(
                "${item.owner} · 播放 ${formatVideoCount(item.views)}",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
        }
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

private fun formatVideoCount(value: Long): String = when {
    value >= 100_000_000L -> String.format(Locale.US, "%.1亿", value / 100_000_000.0)
    value >= 10_000L -> String.format(Locale.US, "%.1f万", value / 10_000.0)
    else -> value.toString()
}

private fun formatVideoDate(seconds: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(seconds * 1000L))
