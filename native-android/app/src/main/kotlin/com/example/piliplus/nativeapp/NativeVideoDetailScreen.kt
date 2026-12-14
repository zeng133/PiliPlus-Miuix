package com.example.piliplus.nativeapp

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.PlaySource
import com.example.piliplus.nativeapp.data.repository.VideoDetail
import com.example.piliplus.nativeapp.data.repository.VideoDetailRepository
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NativeVideoDetailScreen(aid: Long, bvid: String, onBack: () -> Unit) {
    val repository = remember { VideoDetailRepository() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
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
    var expandedDescription by remember { mutableStateOf(false) }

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
                AppFileLogger.log("ERROR", "VideoDetail", "Playurl request failed: ${exception.stackTraceToString()}")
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
            AppFileLogger.log("ERROR", "VideoDetail", "Video detail request failed: ${exception.stackTraceToString()}")
        } finally {
            loading = false
        }
    }

    DisposableEffect(activity, detail, selectedCid, selectedQuality, selectedAudioQuality) {
        activity?.onFlutterPlayerEvent = { name, args ->
            when (name) {
                "back" -> onBack()
                "qualityChange" -> {
                    val id = (args["id"] as? Number)?.toInt()
                    val video = detail
                    if (id != null && video != null) {
                        loadStream(video, selectedCid, id, selectedAudioQuality)
                    }
                }
                "audioChange" -> {
                    val id = (args["id"] as? Number)?.toInt()
                    val video = detail
                    if (video != null) {
                        loadStream(video, selectedCid, selectedQuality, id)
                    }
                }
                "partChange" -> {
                    val cid = (args["cid"] as? Number)?.toLong()
                    val video = detail
                    if (cid != null && video != null) loadStream(video, cid)
                }
                "retry" -> detail?.let {
                    loadStream(it, selectedCid, selectedQuality, selectedAudioQuality)
                }
            }
        }
        onDispose {
            activity?.onFlutterPlayerEvent = null
            activity?.sendPlayerCommand("stop")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            ) {
                FlutterPlayerHost(Modifier.fillMaxSize())
                if (playLoading && playSource == null) {
                    Text(
                        "正在获取播放地址…",
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(CircleShape)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        color = MiuixTheme.colorScheme.onSurface,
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

                if (playError != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("播放地址获取失败", style = MiuixTheme.textStyles.title3)
                            Text(playError.orEmpty(), style = MiuixTheme.textStyles.body2)
                            Button(
                                onClick = {
                                    detail?.let {
                                        loadStream(it, selectedCid, selectedQuality, selectedAudioQuality)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text("重新获取") }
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
