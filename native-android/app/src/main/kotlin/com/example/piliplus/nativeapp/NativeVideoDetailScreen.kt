package com.example.piliplus.nativeapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.VideoDetail
import com.example.piliplus.nativeapp.data.repository.VideoDetailRepository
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

    val exoPlayer = remember(context) { ExoPlayer.Builder(context).build() }
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }
    LaunchedEffect(playUrl) {
        val url = playUrl ?: return@LaunchedEffect
        exoPlayer.setMediaItem(MediaItem.fromUri(url))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BackNavigationIcon(onClick = onBack)
            Text("视频详情", style = MiuixTheme.textStyles.title1)
        }
        AndroidView(
            factory = { viewContext -> PlayerView(viewContext).apply { useController = true; player = exoPlayer } },
            update = { it.player = exoPlayer },
            modifier = Modifier.fillMaxWidth().height(220.dp),
        )
        if (playLoading) Text("正在获取播放地址…", modifier = Modifier.padding(horizontal = 12.dp))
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
        if (loading) {
            Text("正在加载视频信息…", modifier = Modifier.padding(horizontal = 12.dp))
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
        detail?.let { video ->
            Column(modifier = Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(video.title, style = MiuixTheme.textStyles.title2)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(model = video.ownerFace, contentDescription = "UP 主头像", modifier = Modifier.height(40.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(video.owner, style = MiuixTheme.textStyles.body1)
                        Text("播放 ${video.views} · 点赞 ${video.likes}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
                Text("投币 ${video.coins} · 收藏 ${video.favorites}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                if (video.description.isNotBlank()) {
                    Text("简介", style = MiuixTheme.textStyles.title3)
                    Text(video.description, style = MiuixTheme.textStyles.body2)
                }
                if (video.parts.size > 1) {
                    Text("分 P", style = MiuixTheme.textStyles.title3)
                    video.parts.forEach { part ->
                        Button(onClick = { loadStream(video, part.cid) }, modifier = Modifier.fillMaxWidth(), enabled = !playLoading) {
                            Text(if (selectedCid == part.cid) "正在播放：P${part.page} ${part.title}" else "P${part.page} ${part.title}")
                        }
                    }
                }
            }
        }
    }
}
