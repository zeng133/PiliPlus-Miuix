package com.example.piliplus.nativeapp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.model.PopularVideo
import com.example.piliplus.nativeapp.data.repository.AccountRepository
import com.example.piliplus.nativeapp.data.repository.BiliUser
import com.example.piliplus.nativeapp.data.repository.HomeFeedRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NativeHomeTopBar(
    user: BiliUser?,
    onOpenSearch: () -> Unit,
    onOpenMine: () -> Unit,
) {
    Row(
        // The custom Scaffold top bar does not automatically consume status-bar insets.
        modifier = Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.weight(1f).height(42.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer)
                .clickable(onClick = onOpenSearch)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(
                imageVector = MiuixIcons.Basic.Search,
                contentDescription = "搜索",
                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                "搜索视频、番剧",
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
        }
        IconButton(onClick = onOpenMine) {
            if (!user?.face.isNullOrBlank()) {
                AsyncImage(
                    model = user?.face,
                    contentDescription = "我的",
                    modifier = Modifier.size(34.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    imageVector = MiuixIcons.Contacts,
                    contentDescription = "我的",
                    tint = MiuixTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
internal fun NativeHomeScreen(
    modifier: Modifier = Modifier,
    onOpenVideo: (Long, String) -> Unit,
) {
    val repository = remember { HomeFeedRepository() }
    val gridState = rememberLazyGridState()
    val pullState = rememberPullToRefreshState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var videos by remember { mutableStateOf<List<PopularVideo>>(emptyList()) }
    var page by remember { mutableIntStateOf(-1) }
    var loading by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var canLoadMore by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    suspend fun loadPage(reset: Boolean) {
        if (loading || (!reset && !canLoadMore)) return
        loading = true
        error = null
        try {
            val nextPage = if (reset) 0 else page + 1
            val result = repository.load(
                recommendations = selectedTab == 0,
                page = nextPage,
            )
            videos = if (reset) result else videos + result
            page = nextPage
            canLoadMore = result.isNotEmpty()
        } catch (cancelled: CancellationException) {
            // Leaving the page cancels its LaunchedEffect; this is not a feed error.
            throw cancelled
        } catch (exception: Exception) {
            error = exception.message ?: "首页内容加载失败"
        } finally {
            loading = false
            refreshing = false
        }
    }

    LaunchedEffect(selectedTab) {
        videos = emptyList()
        page = -1
        canLoadMore = true
        error = null
        loadPage(reset = true)
    }

    LaunchedEffect(refreshing) {
        if (refreshing) {
            loadPage(reset = true)
            refreshing = false
        }
    }

    LaunchedEffect(gridState, selectedTab) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }.collect { lastVisible ->
            if (
                videos.isNotEmpty() &&
                lastVisible >= videos.size - 4 &&
                !loading &&
                canLoadMore
            ) {
                loadPage(reset = false)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TabRow(
            tabs = listOf("推荐", "热门"),
            selectedTabIndex = selectedTab,
            onTabSelected = { selectedTab = it },
            modifier = Modifier.fillMaxWidth(),
            colors = TabRowDefaults.tabRowColors(
                backgroundColor = MiuixTheme.colorScheme.surface,
                contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                selectedBackgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                selectedContentColor = MiuixTheme.colorScheme.onBackground,
            ),
        )

        PullToRefresh(
            isRefreshing = refreshing,
            onRefresh = { refreshing = true },
            modifier = Modifier.fillMaxSize(),
            pullToRefreshState = pullState,
        ) {
            when {
                videos.isEmpty() && loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("正在加载首页内容…", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
                videos.isEmpty() && error != null -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("加载失败：${error.orEmpty()}", color = MiuixTheme.colorScheme.error)
                        Text(
                            "下拉页面可重试",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                }
                videos.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无内容", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 110.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(videos, key = { "${it.aid}-${it.bvid}" }) { video ->
                            HomeVideoCard(video = video, onClick = { onOpenVideo(video.aid, video.bvid) })
                        }
                        if (loading) {
                            item {
                                Text(
                                    "正在加载更多…",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        if (error != null) {
                            item {
                                Text(
                                    "加载更多失败：${error.orEmpty()}",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeVideoCard(
    video: PopularVideo,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        cornerRadius = 12.dp,
        showIndication = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f)
                    .background(MiuixTheme.colorScheme.surfaceVariant),
            ) {
                if (video.cover.isNotBlank()) {
                    AsyncImage(
                        model = video.cover,
                        contentDescription = video.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
                if (video.durationSeconds > 0) {
                    Card(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
                        cornerRadius = 5.dp,
                    ) {
                        Text(
                            video.durationText,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                }
            }
            Text(
                video.title,
                modifier = Modifier.padding(horizontal = 9.dp),
                maxLines = 2,
                style = MiuixTheme.textStyles.body1,
            )
            Text(
                listOf(video.owner, video.playCountText).filter { it.isNotBlank() }.joinToString(" · "),
                modifier = Modifier.padding(start = 9.dp, end = 9.dp, bottom = 8.dp),
                maxLines = 1,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}
