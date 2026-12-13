package com.example.piliplus.nativeapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items as columnItems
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.AccountRepository
import com.example.piliplus.nativeapp.data.repository.BiliRelationPage
import com.example.piliplus.nativeapp.data.repository.BiliRelationTag
import com.example.piliplus.nativeapp.data.repository.BiliRelationUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val RELATION_PAGE_SIZE = 20

@Composable
internal fun NativeFollowingScreen(mid: Long) {
    NativeRelationListScreen(mid = mid, fans = false)
}

@Composable
internal fun NativeFansScreen(mid: Long) {
    NativeRelationListScreen(mid = mid, fans = true)
}

/**
 * Native implementation based on the original PiliPlus FollowController /
 * FollowChildController / FansController lifecycle.
 *
 * Group metadata and the active list are independent requests. Each refresh
 * supersedes the previous list request; pagination appends only to the current
 * generation. A failed request always leaves loading state and exposes retry.
 */
@Composable
private fun NativeRelationListScreen(
    mid: Long,
    fans: Boolean,
) {
    val repository = remember { AccountRepository() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()

    val ownerMid = repository.accountCookieMid()
    val cachedMid = repository.cachedCurrentUser()?.mid
    val isOwner = ownerMid == mid || cachedMid == mid

    var groups by remember(mid, fans) {
        mutableStateOf(listOf(BiliRelationTag(tagId = null, name = "全部关注", count = null)))
    }
    var selectedGroupIndex by remember(mid, fans) { mutableIntStateOf(0) }
    var groupsLoading by remember(mid, fans) { mutableStateOf(false) }
    var groupsError by remember(mid, fans) { mutableStateOf<String?>(null) }

    val selectedTagId = if (!fans && isOwner) {
        groups.getOrNull(selectedGroupIndex)?.tagId
    } else {
        null
    }

    var users by remember(mid, fans) { mutableStateOf<List<BiliRelationUser>>(emptyList()) }
    var total by remember(mid, fans) { mutableIntStateOf(0) }
    var page by remember(mid, fans) { mutableIntStateOf(0) }
    var loading by remember(mid, fans) { mutableStateOf(true) }
    var loadingMore by remember(mid, fans) { mutableStateOf(false) }
    var hasMore by remember(mid, fans) { mutableStateOf(true) }
    var error by remember(mid, fans) { mutableStateOf<String?>(null) }
    var orderType by remember(mid, fans) { mutableStateOf("") }

    // A generation identifies the currently selected tab / sort / refresh.
    // It prevents a slow response from an old request replacing newer data.
    var generation by remember(mid, fans) { mutableIntStateOf(0) }
    var activeJob by remember(mid, fans) { mutableStateOf<Job?>(null) }

    fun requestPage(reset: Boolean) {
        if (!reset && (loading || loadingMore || !hasMore)) return

        val requestGeneration: Int
        val requestedPage: Int
        if (reset) {
            generation += 1
            requestGeneration = generation
            activeJob?.cancel()
            requestedPage = 1
            users = emptyList()
            page = 0
            total = 0
            hasMore = true
            loading = true
            loadingMore = false
            error = null
        } else {
            requestGeneration = generation
            requestedPage = page + 1
            loadingMore = true
            error = null
        }

        activeJob = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    repository.loadRelations(
                        mid = mid,
                        fans = fans,
                        page = requestedPage,
                        pageSize = RELATION_PAGE_SIZE,
                        orderType = if (fans) "attention" else orderType,
                        tagId = selectedTagId,
                    )
                }

                if (requestGeneration == generation) {
                    val updated = if (reset) result.items else users + result.items
                    users = updated
                    total = result.total
                    page = requestedPage
                    hasMore = when {
                        result.items.isEmpty() -> false
                        result.total > 0 -> updated.size < result.total
                        else -> result.items.size >= RELATION_PAGE_SIZE
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                if (requestGeneration == generation) {
                    error = exception.message ?: "列表加载失败"
                    if (!reset) hasMore = false
                }
            } finally {
                if (requestGeneration == generation) {
                    loading = false
                    loadingMore = false
                    activeJob = null
                }
            }
        }
    }

    // Like the original FollowController, group tags load independently from
    // the child list controller. A tag API failure must not block followings.
    LaunchedEffect(mid, fans, isOwner) {
        if (!fans && isOwner) {
            groupsLoading = true
            groupsError = null
            try {
                val loaded = withContext(Dispatchers.IO) {
                    repository.loadFollowingTags()
                }
                groups = listOf(
                    BiliRelationTag(tagId = null, name = "全部关注", count = null),
                ) + loaded
                selectedGroupIndex = 0
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                groupsError = exception.message ?: "分组加载失败"
                groups = listOf(
                    BiliRelationTag(tagId = null, name = "全部关注", count = null),
                )
                selectedGroupIndex = 0
            } finally {
                groupsLoading = false
            }
        } else {
            groups = listOf(BiliRelationTag(tagId = null, name = "全部关注", count = null))
            selectedGroupIndex = 0
        }
    }

    // Every route/tab/sort starts a fresh page-one request. This is separate
    // from the tag request and never waits for it.
    LaunchedEffect(mid, fans, orderType, selectedTagId) {
        listState.scrollToItem(0)
        gridState.scrollToItem(0)
        requestPage(reset = true)

        // Some first-entry transitions can leave the first request pending
        // while the same request succeeds when manually retried. Mirror the
        // user's refresh action once automatically instead of leaving an
        // endless initial spinner. Do not retry if the first request already
        // completed (including a legitimate empty result or a visible error).
        delay(1_800)
        val stillWaiting = snapshotFlow { loading && users.isEmpty() }.first()
        if (stillWaiting) {
            requestPage(reset = true)
        }
    }

    // Load more only near the end, matching CommonListController's
    // onLoadMore/isEnd behavior.
    LaunchedEffect(mid, fans, selectedTagId, orderType, users.size, hasMore, loading, loadingMore) {
        snapshotFlow {
            if (fans) {
                gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            } else {
                listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            }
        }.collect { lastVisible ->
            if (
                lastVisible >= 0 &&
                users.isNotEmpty() &&
                lastVisible >= users.size - 3 &&
                hasMore &&
                !loading &&
                !loadingMore &&
                error == null
            ) {
                requestPage(reset = false)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (!fans && isOwner) {
            TabRow(
                tabs = groups.map { group ->
                    group.count?.let { "${group.name}($it)" } ?: group.name
                },
                selectedTabIndex = selectedGroupIndex.coerceIn(0, groups.lastIndex.coerceAtLeast(0)),
                onTabSelected = { selectedGroupIndex = it },
                modifier = Modifier.fillMaxWidth(),
                colors = TabRowDefaults.tabRowColors(
                    backgroundColor = MiuixTheme.colorScheme.surface,
                    contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    selectedBackgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                    selectedContentColor = MiuixTheme.colorScheme.onBackground,
                ),
            )
            if (groupsError != null) {
                Text(
                    "分组加载失败：${groupsError.orEmpty()}",
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    color = MiuixTheme.colorScheme.error,
                    style = MiuixTheme.textStyles.body2,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!fans && isOwner) {
                Button(
                    onClick = {
                        orderType = if (orderType.isBlank()) "attention" else ""
                    },
                ) {
                    Text(if (orderType.isBlank()) "最近关注" else "最常访问")
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { requestPage(reset = true) },
                enabled = true,
            ) {
                Text(if (loading) "重新加载" else if (loadingMore) "加载中…" else "刷新")
            }
        }

        when {
            loading && users.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text("正在加载…", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        Button(onClick = { requestPage(reset = true) }) {
                            Text("重新加载")
                        }
                    }
                }
            }
            error != null && users.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(error.orEmpty(), color = MiuixTheme.colorScheme.error)
                    Button(onClick = { requestPage(reset = true) }) {
                        Text("重新加载")
                    }
                }
            }
            users.isEmpty() -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        if (fans) "暂时没有粉丝" else "该分组暂无关注",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Button(onClick = { requestPage(reset = true) }) {
                        Text("刷新")
                    }
                }
            }
            fans -> {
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
                                error.orEmpty(),
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                color = MiuixTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            else -> {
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
                                error.orEmpty(),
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
                    modifier = Modifier.size(42.dp).clip(CircleShape).padding(8.dp),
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
                    if (showFollowState) "已关注" else if (fans) "粉丝" else "关注",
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
