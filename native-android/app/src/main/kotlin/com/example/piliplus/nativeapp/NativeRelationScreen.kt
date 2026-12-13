package com.example.piliplus.nativeapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as columnItems
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import com.example.piliplus.nativeapp.data.repository.AccountRepository
import com.example.piliplus.nativeapp.data.repository.BiliRelationUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.collect
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * A standalone route for the original PiliPlus following / followers pages.
 * The list is paged and uses the compact two-column layout of the original
 * FollowTypePage instead of being embedded in the Mine screen.
 */
@Composable
internal fun NativeFollowingScreen(mid: Long) {
    NativeRelationListScreen(mid = mid, fans = false)
}

@Composable
internal fun NativeFansScreen(mid: Long) {
    NativeRelationListScreen(mid = mid, fans = true)
}

@Composable
private fun NativeRelationListScreen(
    mid: Long,
    fans: Boolean,
) {
    val repository = remember { AccountRepository() }
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val cachedUser = remember { repository.cachedCurrentUser() }
    val isOwner = cachedUser?.mid == mid

    var users by remember { mutableStateOf<List<BiliRelationUser>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var order by remember { mutableStateOf("") }
    var relationMeta by remember { mutableStateOf<com.example.piliplus.nativeapp.data.repository.BiliRelationPage?>(null) }
    var retryCounter by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val pullState = rememberPullToRefreshState()

    suspend fun loadPage(reset: Boolean) {
        if (loading || loadingMore) return
        if (!reset && total > 0 && users.size >= total) return
        if (reset) loading = true else loadingMore = true
        error = null
        try {
            val nextPage = if (reset) 1 else page + 1
            val result = repository.loadRelations(
                mid = mid,
                fans = fans,
                page = nextPage,
                pageSize = 20,
                orderType = order,
            )
            users = if (reset) result.items else users + result.items
            total = result.total
            page = nextPage
            relationMeta = result
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (exception: Exception) {
            error = exception.message ?: "列表加载失败"
        } finally {
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(mid, fans, order, retryCounter) {
        users = emptyList()
        page = 0
        total = 0
        relationMeta = null
        gridState.scrollToItem(0)
        listState.scrollToItem(0)
        loadPage(reset = true)
    }

    LaunchedEffect(refreshing) {
        if (refreshing) {
            loadPage(reset = true)
            refreshing = false
        }
    }

    LaunchedEffect(gridState, listState, mid, fans, order) {
        snapshotFlow {
            if (fans) {
                gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            } else {
                listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            }
        }.collect { lastVisible ->
            val currentSize = users.size
            val hasMore = if (total > 0) currentSize < total else currentSize > 0 && currentSize % 20 == 0
            if (
                lastVisible >= 0 &&
                currentSize > 0 &&
                lastVisible >= currentSize - 4 &&
                hasMore &&
                !loading &&
                !loadingMore &&
                error == null
            ) {
                loadPage(reset = false)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!fans && isOwner) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                Button(onClick = { order = if (order.isBlank()) "attention" else "" }) {
                    Text(if (order.isBlank()) "最近关注" else "最常访问")
                }
            }
        }

        PullToRefresh(
            isRefreshing = refreshing,
            onRefresh = { refreshing = true },
            modifier = Modifier.fillMaxSize(),
            pullToRefreshState = pullState,
        ) {
        when {
            users.isEmpty() && loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("正在加载…", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                }
            }
            users.isEmpty() && error != null -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(error.orEmpty(), color = MiuixTheme.colorScheme.error)
                    Button(onClick = { retryCounter++ }) {
                        Text("重新加载")
                    }
                }
            }
            users.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("接口返回 0 条记录", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Text("接口：${relationMeta?.endpoint ?: if (fans) "/x/relation/fans" else "/x/relation/followings"}")
                    Text("UID：$mid")
                    Text("本机 Cookie：${relationMeta?.cookieNames?.sorted()?.joinToString().orEmpty().ifBlank { "未发现" }}")
                    Text("响应：${relationMeta?.responseMessage.orEmpty()}")
                    Button(onClick = { retryCounter++ }) {
                        Text("重新加载")
                    }
                }
            }
            else -> {
                if (fans) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        state = gridState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(users, key = { it.mid }) { user ->
                            RelationUserCard(user = user, fans = true, showFollowState = false)
                        }
                        if (loadingMore) {
                            item {
                                Text(
                                    "正在加载更多…",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        if (error != null) {
                            item {
                                Text(
                                    "加载更多失败：${error.orEmpty()}",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    color = MiuixTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        columnItems(users, key = { it.mid }) { user ->
                            FollowingUserRow(user = user, showFollowState = isOwner)
                        }
                        if (loadingMore) {
                            item {
                                Text(
                                    "正在加载更多…",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        if (error != null) {
                            item {
                                Text(
                                    "加载更多失败：${error.orEmpty()}",
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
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
}

@Composable
private fun RelationUserCard(
    user: BiliRelationUser,
    fans: Boolean,
    showFollowState: Boolean,
) {
    Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            if (user.face.isNotBlank()) {
                AsyncImage(
                    model = user.face,
                    contentDescription = user.name,
                    modifier = Modifier.size(42.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier.size(42.dp).clip(CircleShape)
                        .padding(8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(user.name.take(1))
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(user.name, maxLines = 1, style = MiuixTheme.textStyles.body1)
                Text(
                    when {
                        showFollowState -> "已关注"
                        fans -> "粉丝"
                        else -> "关注"
                    },
                    maxLines = 1,
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun FollowingUserRow(
    user: BiliRelationUser,
    showFollowState: Boolean,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = user.face,
            contentDescription = user.name,
            modifier = Modifier.size(46.dp).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(user.name, maxLines = 1, style = MiuixTheme.textStyles.body1)
            Text(
                user.sign.ifBlank { "UID：${user.mid}" },
                maxLines = 1,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        if (showFollowState) {
            Card(cornerRadius = 14.dp) {
                Text(
                    if (user.attribute == -1) "关注" else "已关注",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
