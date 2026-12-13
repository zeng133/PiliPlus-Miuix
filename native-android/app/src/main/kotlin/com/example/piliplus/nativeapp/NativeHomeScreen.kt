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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Velocity
import androidx.compose.runtime.mutableFloatStateOf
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
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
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

internal class NativeHomeUiState {
    var selectedTab by mutableIntStateOf(0)
    var videos by mutableStateOf<List<PopularVideo>>(emptyList())
    var page by mutableIntStateOf(-1)
    var loadedTab by mutableIntStateOf(-1)
    var loading by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var canLoadMore by mutableStateOf(true)
    var error by mutableStateOf<String?>(null)
}

@Composable
internal fun NativeHomeScreen(
    homeState: NativeHomeUiState,
    onOpenVideo: (Long, String) -> Unit,
) {
    val repository = remember { HomeFeedRepository() }
    val gridState = rememberLazyGridState()
    var pullDistance by remember { mutableFloatStateOf(0f) }
    val refreshThreshold = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }

    suspend fun loadPage(reset: Boolean) {
        if (homeState.loading) {
            homeState.refreshing = false
            return
        }
        if (!reset && !homeState.canLoadMore) return
        homeState.loading = true
        homeState.error = null
        try {
            val nextPage = if (reset) 0 else homeState.page + 1
            val result = repository.load(
                recommendations = homeState.selectedTab == 0,
                page = nextPage,
            )
            homeState.videos = if (reset) result else homeState.videos + result
            homeState.page = nextPage
            homeState.canLoadMore = result.isNotEmpty()
        } catch (cancelled: CancellationException) {
            // Screen navigation cancels this request; cancellation is not a feed error.
            throw cancelled
        } catch (exception: Exception) {
            homeState.error = exception.message ?: "首页内容加载失败"
        } finally {
            homeState.loading = false
            homeState.refreshing = false
        }
    }

    val refreshConnection = remember(gridState, homeState, refreshThreshold) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y < 0f && pullDistance > 0f) {
                    val consumed = minOf(-available.y, pullDistance)
                    pullDistance -= consumed
                    return Offset(0f, -consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (
                    available.y > 0f &&
                    gridState.firstVisibleItemIndex == 0 &&
                    gridState.firstVisibleItemScrollOffset == 0 &&
                    !homeState.refreshing
                ) {
                    pullDistance = (pullDistance + available.y).coerceAtMost(refreshThreshold * 1.5f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val shouldRefresh = pullDistance >= refreshThreshold
                pullDistance = 0f
                if (shouldRefresh && !homeState.refreshing && !homeState.loading) {
                    homeState.refreshing = true
                }
                return Velocity.Zero
            }
        }
    }

    LaunchedEffect(homeState.selectedTab) {
        val tabChanged = homeState.loadedTab != homeState.selectedTab
        if (tabChanged) {
            homeState.videos = emptyList()
            homeState.page = -1
            homeState.canLoadMore = true
            homeState.error = null
            homeState.loadedTab = homeState.selectedTab
        }
        if (tabChanged || (homeState.videos.isEmpty() && homeState.error == null && !homeState.loading)) {
            loadPage(reset = true)
        }
    }

    LaunchedEffect(homeState.refreshing) {
        if (homeState.refreshing) {
            loadPage(reset = true)
        }
    }

    LaunchedEffect(gridState, homeState.selectedTab) {
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        }.collect { lastVisible ->
            if (
                homeState.videos.isNotEmpty() &&
                lastVisible >= homeState.videos.size - 4 &&
                !homeState.loading &&
                homeState.canLoadMore
            ) {
                loadPage(reset = false)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        TabRow(
            tabs = listOf("推荐", "热门"),
            selectedTabIndex = homeState.selectedTab,
            onTabSelected = { homeState.selectedTab = it },
            modifier = Modifier.fillMaxWidth(),
            colors = TabRowDefaults.tabRowColors(
                backgroundColor = MiuixTheme.colorScheme.surface,
                contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                selectedBackgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                selectedContentColor = MiuixTheme.colorScheme.onBackground,
            ),
        )

        if (homeState.refreshing || pullDistance > 0f) {
            Text(
                when {
                    homeState.refreshing -> "正在刷新…"
                    pullDistance >= refreshThreshold -> "松开刷新"
                    else -> "下拉刷新"
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2,
            )
        }

        when {
            homeState.videos.isEmpty() && homeState.loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("正在加载首页内容…", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
            homeState.videos.isEmpty() && homeState.error != null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("加载失败：${homeState.error.orEmpty()}", color = MiuixTheme.colorScheme.error)
                    top.yukonga.miuix.kmp.basic.Button(
                        onClick = { homeState.refreshing = true },
                    ) { Text("重新加载") }
                }
            }
            homeState.videos.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无内容", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    state = gridState,
                    modifier = Modifier.fillMaxSize().nestedScroll(refreshConnection),
                    contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(homeState.videos, key = { "${it.aid}-${it.bvid}" }) { video ->
                        HomeVideoCard(video = video, onClick = { onOpenVideo(video.aid, video.bvid) })
                    }
                    if (homeState.loading) {
                        item {
                            Text(
                                "正在加载更多…",
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                    if (homeState.error != null) {
                        item {
                            Text(
                                "加载更多失败：${homeState.error.orEmpty()}",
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
