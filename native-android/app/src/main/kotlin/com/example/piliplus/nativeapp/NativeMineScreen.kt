package com.example.piliplus.nativeapp

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.AccountRepository
import com.example.piliplus.nativeapp.data.repository.BiliRelationUser
import com.example.piliplus.nativeapp.data.repository.BiliUser
import com.example.piliplus.nativeapp.data.repository.MinePreviewItem
import com.example.piliplus.nativeapp.data.repository.MineRepository
import com.example.piliplus.nativeapp.data.repository.MineSectionData
import com.example.piliplus.nativeapp.data.repository.MineSectionKey
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Download
import top.yukonga.miuix.kmp.icon.extended.Favorites
import top.yukonga.miuix.kmp.icon.extended.Messages
import top.yukonga.miuix.kmp.icon.extended.Playlist
import top.yukonga.miuix.kmp.icon.extended.Recent
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Theme
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NativeMineScreen(
    active: Boolean,
    onSubPageChanged: (String?, () -> Unit) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenVideo: (Long, String) -> Unit,
) {
    val context = LocalContext.current
    val minePreferences = remember {
        context.getSharedPreferences("native_mine", Context.MODE_PRIVATE)
    }
    var visibleSections by remember {
        mutableStateOf(
            minePreferences.getString("sections", MineSectionKey.FAVORITES.name)
                .orEmpty()
                .split(",")
                .mapNotNull { name -> MineSectionKey.values().firstOrNull { it.name == name } }
                .distinct(),
        )
    }
    val accountRepository = remember { AccountRepository() }
    val mineRepository = remember { MineRepository() }
    val scope = rememberCoroutineScope()
    val scrollState = rememberLazyListState()

    // NativeMineScreen is removed from composition when switching bottom tabs.
    // Seed it from the app-scoped account cache so returning to Mine never flashes
    // the initial "loading account" state or repeats the initial nav verification.
    var user by remember { mutableStateOf(accountRepository.cachedCurrentUser()) }
    var accountLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    val pullToRefreshState = rememberPullToRefreshState()
    var initialVerifyDone by remember { mutableStateOf(user != null) }
    var loginPanelVisible by remember { mutableStateOf(false) }
    var loginMethod by remember { mutableStateOf("password") }
    var cookieInput by remember { mutableStateOf("") }
    var accountMessage by remember { mutableStateOf<String?>(null) }
    var pageMessage by remember { mutableStateOf<String?>(null) }
    var relationPage by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    var relationRefreshKey by remember { mutableStateOf(0) }

    val sectionData = remember { mutableStateMapOf<MineSectionKey, MineSectionData>() }
    val sectionLoading = remember { mutableStateMapOf<MineSectionKey, Boolean>() }
    val sectionErrors = remember { mutableStateMapOf<MineSectionKey, String>() }

    suspend fun refreshAccount() {
        accountLoading = true
        accountMessage = null
        try {
            user = accountRepository.verifyCurrentAccount()
            loginPanelVisible = false
            cookieInput = ""
            accountMessage = null
        } catch (e: Exception) {
            // Keep the last verified profile on transient network/API errors.
            // A confirmed logged-out response clears the repository cache itself.
            user = accountRepository.cachedCurrentUser()
            accountMessage = e.message ?: "账号验证失败"
        } finally {
            accountLoading = false
        }
    }

    fun refreshSection(section: MineSectionKey) {
        val mid = user?.mid ?: return
        scope.launch {
            sectionLoading[section] = true
            sectionErrors.remove(section)
            try {
                sectionData[section] = mineRepository.load(section, mid)
            } catch (e: Exception) {
                sectionErrors[section] = e.message ?: "加载失败"
            } finally {
                sectionLoading[section] = false
            }
        }
    }

    suspend fun refreshAllSections() {
        val mid = user?.mid ?: return
        visibleSections.forEach { section ->
            sectionLoading[section] = true
            sectionErrors.remove(section)
        }
        visibleSections.forEach { section ->
            try {
                sectionData[section] = mineRepository.load(section, mid)
            } catch (e: Exception) {
                sectionErrors[section] = e.message ?: "加载失败"
            } finally {
                sectionLoading[section] = false
            }
        }
    }

    LaunchedEffect(active) {
        if (active && !initialVerifyDone) {
            initialVerifyDone = true
            if (accountRepository.hasLoginCookies()) {
                refreshAccount()
            } else {
                accountLoading = false
            }
        }
    }

    LaunchedEffect(user?.mid, visibleSections) {
        val currentUser = user
        if (currentUser == null) {
            sectionData.clear()
            sectionLoading.clear()
            sectionErrors.clear()
        } else {
            refreshAllSections()
        }
    }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            try {
                if (user != null) {
                    refreshAccount()
                    refreshAllSections()
                }
            } finally {
                isRefreshing = false
            }
        }
    }

    LaunchedEffect(relationPage, relationRefreshKey) {
        val page = relationPage
        if (page == null) onSubPageChanged(null) {}
        else onSubPageChanged(if (page.second) "粉丝" else "关注") {
            relationPage = null
        }
    }

    suspend fun openSection(section: MineSectionKey) {
        val sectionIndex = visibleSections.indexOf(section)
        if (sectionIndex < 0) {
            pageMessage = "请先在设置中启用「${section.title}」卡片"
            return
        }
        val loginPanelOffset = if (loginPanelVisible && user == null) 1 else 0
        scrollState.animateScrollToItem(3 + loginPanelOffset + sectionIndex)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = { isRefreshing = true },
            modifier = if (relationPage == null) Modifier.fillMaxSize() else Modifier.size(0.dp),
            pullToRefreshState = pullToRefreshState,
        ) {
            LazyColumn(
                state = scrollState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 132.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
            item(key = "mine-header-actions") {
                MineHeaderActions(
                    onOpenSearch = onOpenSearch,
                    onSwitchAccount = {
                        if (user != null) {
                            pageMessage = "切换账号前请先退出当前账号"
                            loginPanelVisible = true
                        } else {
                            loginPanelVisible = true
                        }
                    },
                    onToggleTheme = onToggleTheme,
                    onOpenSettings = onOpenSettings,
                )
            }

            item(key = "mine-user-info") {
                MineUserInfo(
                    user = user,
                    loading = accountLoading,
                    onClick = {
                        if (user == null) {
                            loginPanelVisible = !loginPanelVisible
                        } else {
                            pageMessage = "当前账号 UID：${user?.mid}"
                        }
                    },
                    onFollowing = {
                        user?.let { relationPage = it.mid to false }
                    },
                    onFollowers = {
                        user?.let { relationPage = it.mid to true }
                    },
                    onDynamics = {
                        pageMessage = "动态页面尚未迁移"
                    },
                )
            }

            item(key = "mine-quick-actions") {
                MineQuickActions(
                    onOffline = { pageMessage = "离线缓存页面尚未迁移" },
                    onHistory = { scope.launch { openSection(MineSectionKey.HISTORY) } },
                    onSubscriptions = { scope.launch { openSection(MineSectionKey.SUBSCRIPTIONS) } },
                    onLater = { scope.launch { openSection(MineSectionKey.LATER) } },
                )
            }

            if (loginPanelVisible && user == null) {
                item(key = "mine-login-panel") {
                    MineLoginPanel(
                        loginMethod = loginMethod,
                        onMethodChanged = { loginMethod = it },
                        cookieInput = cookieInput,
                        onCookieChanged = { cookieInput = it },
                        message = accountMessage,
                        busy = accountLoading,
                        onBack = { loginPanelVisible = false },
                        onLoginSuccess = { scope.launch { refreshAccount() } },
                        onImportCookie = {
                            scope.launch {
                                accountLoading = true
                                accountMessage = null
                                try {
                                    accountRepository.importCookie(cookieInput)
                                    refreshAccount()
                                } catch (e: Exception) {
                                    accountMessage = e.message ?: "Cookie 导入失败"
                                    accountLoading = false
                                }
                            }
                        },
                    )
                }
            }

            if (MineSectionKey.FAVORITES in visibleSections) {
            item(key = "mine-favorites-section") {
                MinePreviewSection(
                    section = MineSectionKey.FAVORITES,
                    data = sectionData[MineSectionKey.FAVORITES],
                    loading = sectionLoading[MineSectionKey.FAVORITES] == true,
                    error = sectionErrors[MineSectionKey.FAVORITES],
                    onRefresh = { refreshSection(MineSectionKey.FAVORITES) },
                    onOpenItem = { item ->
                        if (item.aid > 0L || item.bvid.isNotBlank()) onOpenVideo(item.aid, item.bvid)
                        else pageMessage = "收藏夹详情页面尚未迁移"
                    },
                )
            }
            }

            if (MineSectionKey.HISTORY in visibleSections) {
            item(key = "mine-history-section") {
                MinePreviewSection(
                    section = MineSectionKey.HISTORY,
                    data = sectionData[MineSectionKey.HISTORY],
                    loading = sectionLoading[MineSectionKey.HISTORY] == true,
                    error = sectionErrors[MineSectionKey.HISTORY],
                    onRefresh = { refreshSection(MineSectionKey.HISTORY) },
                    onOpenItem = { item ->
                        if (item.aid > 0L || item.bvid.isNotBlank()) onOpenVideo(item.aid, item.bvid)
                    },
                )
            }
            }

            if (MineSectionKey.LATER in visibleSections) {
            item(key = "mine-later-section") {
                MinePreviewSection(
                    section = MineSectionKey.LATER,
                    data = sectionData[MineSectionKey.LATER],
                    loading = sectionLoading[MineSectionKey.LATER] == true,
                    error = sectionErrors[MineSectionKey.LATER],
                    onRefresh = { refreshSection(MineSectionKey.LATER) },
                    onOpenItem = { item ->
                        if (item.aid > 0L || item.bvid.isNotBlank()) onOpenVideo(item.aid, item.bvid)
                    },
                )
            }
            }

            if (MineSectionKey.SUBSCRIPTIONS in visibleSections) {
            item(key = "mine-subscriptions-section") {
                MinePreviewSection(
                    section = MineSectionKey.SUBSCRIPTIONS,
                    data = sectionData[MineSectionKey.SUBSCRIPTIONS],
                    loading = sectionLoading[MineSectionKey.SUBSCRIPTIONS] == true,
                    error = sectionErrors[MineSectionKey.SUBSCRIPTIONS],
                    onRefresh = { refreshSection(MineSectionKey.SUBSCRIPTIONS) },
                    onOpenItem = { pageMessage = "订阅详情页面尚未迁移" },
                )
            }
            }

            if (pageMessage != null || accountMessage != null) {
                item(key = "mine-message") {
                    Text(
                        pageMessage ?: accountMessage.orEmpty(),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }

            if (user != null) {
                item(key = "mine-account-footer") {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = { scope.launch { refreshAccount(); refreshAllSections() } },
                            enabled = !accountLoading,
                        ) { Text(if (accountLoading) "刷新中…" else "刷新账号信息") }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                accountRepository.logout()
                                user = null
                                sectionData.clear()
                                loginPanelVisible = true
                                accountMessage = "已退出登录，请使用另一个账号登录"
                            },
                            enabled = !accountLoading,
                        ) { Text("退出登录") }
                    }
                }
            }
        }
        }

        relationPage?.let { page ->
            NativeMineRelationScreen(
                mid = page.first,
                fans = page.second,
            )
        }
    }
}

@Composable
private fun MineHeaderActions(
    onOpenSearch: () -> Unit,
    onSwitchAccount: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.End,
    ) {
        IconButton(onClick = onOpenSearch) {
            Icon(
                imageVector = MiuixIcons.Basic.Search,
                contentDescription = "搜索",
                tint = MiuixTheme.colorScheme.onBackground,
            )
        }
        IconButton(onClick = onSwitchAccount) {
            Icon(
                imageVector = MiuixIcons.Contacts,
                contentDescription = "切换账号",
                tint = MiuixTheme.colorScheme.onBackground,
            )
        }
        IconButton(onClick = onToggleTheme) {
            Icon(
                imageVector = MiuixIcons.Theme,
                contentDescription = "切换主题",
                tint = MiuixTheme.colorScheme.onBackground,
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(
                imageVector = MiuixIcons.Settings,
                contentDescription = "设置",
                tint = MiuixTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun MineUserInfo(
    user: BiliUser?,
    loading: Boolean,
    onClick: () -> Unit,
    onFollowing: () -> Unit,
    onFollowers: () -> Unit,
    onDynamics: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(modifier = Modifier.size(58.dp)) {
                if (!user?.face.isNullOrBlank()) {
                    AsyncImage(
                        model = user?.face,
                        contentDescription = "用户头像",
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier.fillMaxSize().clip(CircleShape)
                            .background(MiuixTheme.colorScheme.surfaceContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Contacts,
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                if (user?.vip == true) {
                    Card(
                        modifier = Modifier.align(Alignment.BottomEnd),
                        cornerRadius = 5.dp,
                    ) {
                        Text(
                            "VIP",
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                            color = MiuixTheme.colorScheme.primary,
                            style = MiuixTheme.textStyles.body2,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Text(
                        when {
                            loading -> "正在加载账号…"
                            user == null -> "点击登录"
                            else -> user.name
                        },
                        style = MiuixTheme.textStyles.title2,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                    if (user != null) {
                        Card(cornerRadius = 5.dp) {
                            Text(
                                "Lv.${user.level}",
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                color = MiuixTheme.colorScheme.primary,
                                style = MiuixTheme.textStyles.body2,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                if (user != null) {
                    Text(
                        "硬币 ${"%.1f".format(user.coin)}     经验 ${user.currentExp}/${user.nextExp}",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    val progress = if (user.nextExp > 0L) {
                        (user.currentExp.toFloat() / user.nextExp.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    Box(
                        modifier = Modifier.fillMaxWidth(0.92f).height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MiuixTheme.colorScheme.surfaceVariant),
                    ) {
                        Box(
                            modifier = Modifier.fillMaxWidth(progress).fillMaxHeight()
                                .background(MiuixTheme.colorScheme.primary),
                        )
                    }
                } else {
                    Text(
                        if (loading) "正在验证登录状态" else "登录后查看账号信息",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            MineStatItem(user?.dynamicCount?.toString() ?: "-", "动态", onDynamics)
            MineStatItem(user?.following?.toString() ?: "-", "关注", onFollowing)
            MineStatItem(user?.followers?.toString() ?: "-", "粉丝", onFollowers)
        }
    }
}

@Composable
private fun MineStatItem(value: String, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.width(88.dp).clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text(value, style = MiuixTheme.textStyles.title2, fontWeight = FontWeight.Bold)
        Text(label, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun MineQuickActions(
    onOffline: () -> Unit,
    onHistory: () -> Unit,
    onSubscriptions: () -> Unit,
    onLater: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        MineQuickAction(
            modifier = Modifier.weight(1f),
            label = "离线缓存",
            image = MiuixIcons.Download,
            onClick = onOffline,
        )
        MineQuickAction(
            modifier = Modifier.weight(1f),
            label = "观看记录",
            image = MiuixIcons.Recent,
            onClick = onHistory,
        )
        MineQuickAction(
            modifier = Modifier.weight(1f),
            label = "我的订阅",
            image = MiuixIcons.Playlist,
            onClick = onSubscriptions,
        )
        MineQuickAction(
            modifier = Modifier.weight(1f),
            label = "稍后再看",
            image = MiuixIcons.Favorites,
            onClick = onLater,
        )
    }
}

@Composable
private fun MineQuickAction(
    modifier: Modifier,
    label: String,
    image: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier,
        onClick = onClick,
        cornerRadius = 14.dp,
        showIndication = true,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = image,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(label, style = MiuixTheme.textStyles.body2, maxLines = 1)
        }
    }
}

@Composable
private fun MinePreviewSection(
    section: MineSectionKey,
    data: MineSectionData?,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onOpenItem: (MinePreviewItem) -> Unit,
) {
    if ((data == null || data.items.isEmpty()) && !loading && error == null) return

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(section.title, style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.Bold)
            data?.count?.let {
                Text(
                    "  $it",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onRefresh, enabled = !loading) {
                Icon(
                    imageVector = MiuixIcons.Refresh,
                    contentDescription = "刷新${section.title}",
                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }

        when {
            loading && data == null -> Text(
                "正在加载…",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            error != null -> Text(
                error,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.error,
            )
            data?.items?.isNotEmpty() == true -> LazyRow(
                contentPadding = PaddingValues(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(data.items, key = { it.id }) { item ->
                    MinePreviewCard(section = section, item = item, onClick = { onOpenItem(item) })
                }
            }
        }
    }
}

@Composable
private fun MinePreviewCard(
    section: MineSectionKey,
    item: MinePreviewItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.width(180.dp).clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(110.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            if (item.cover.isNotBlank()) {
                AsyncImage(
                    model = item.cover,
                    contentDescription = item.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(MiuixTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = when (section) {
                            MineSectionKey.FAVORITES -> MiuixIcons.Favorites
                            MineSectionKey.HISTORY -> MiuixIcons.Recent
                            MineSectionKey.LATER -> MiuixIcons.Playlist
                            MineSectionKey.SUBSCRIPTIONS -> MiuixIcons.Contacts
                        },
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            if (item.badge.isNotBlank()) {
                Card(
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp),
                    cornerRadius = 5.dp,
                ) {
                    Text(
                        item.badge,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
            if (item.progressLabel.isNotBlank()) {
                Card(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(5.dp),
                    cornerRadius = 5.dp,
                ) {
                    Text(
                        item.progressLabel,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                        style = MiuixTheme.textStyles.body2,
                    )
                }
            }
            item.progressFraction?.let { fraction ->
                Box(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                        .height(3.dp)
                        .background(MiuixTheme.colorScheme.secondaryContainer),
                ) {
                    Box(
                        modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight()
                            .background(MiuixTheme.colorScheme.primary),
                    )
                }
            }
        }
        Text(
            item.title,
            modifier = Modifier.padding(start = 2.dp),
            maxLines = if (section == MineSectionKey.FAVORITES) 1 else 2,
            style = MiuixTheme.textStyles.body1,
            fontWeight = FontWeight.Medium,
        )
        if (section == MineSectionKey.FAVORITES && item.subtitle.isNotBlank()) {
            Text(
                item.subtitle,
                modifier = Modifier.padding(start = 2.dp),
                maxLines = 1,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun MineLoginPanel(
    loginMethod: String,
    onMethodChanged: (String) -> Unit,
    cookieInput: String,
    onCookieChanged: (String) -> Unit,
    message: String?,
    busy: Boolean,
    onBack: () -> Unit,
    onLoginSuccess: () -> Unit,
    onImportCookie: () -> Unit,
) {
    val methods = listOf("password" to "密码", "sms" to "短信", "qr" to "扫码", "cookie" to "Cookie")
    Card(modifier = Modifier.fillMaxWidth(), cornerRadius = 18.dp) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("登录 Bilibili", style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Button(onClick = onBack) { Text("收起") }
            }
            TabRow(
                tabs = methods.map { it.second },
                selectedTabIndex = methods.indexOfFirst { it.first == loginMethod }.coerceAtLeast(0),
                onTabSelected = { onMethodChanged(methods[it].first) },
                modifier = Modifier.fillMaxWidth(),
                colors = TabRowDefaults.tabRowColors(
                    backgroundColor = MiuixTheme.colorScheme.surfaceContainer,
                    contentColor = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    selectedBackgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                    selectedContentColor = MiuixTheme.colorScheme.onBackground,
                ),
            )
            when (loginMethod) {
                "qr" -> NativeQrLoginScreen(
                    onBack = onBack,
                    onLoginSuccess = onLoginSuccess,
                )
                "password", "sms" -> NativeCredentialLoginScreen(
                    mode = loginMethod,
                    onLoginSuccess = onLoginSuccess,
                )
                "cookie" -> {
                    TextField(
                        value = cookieInput,
                        onValueChange = onCookieChanged,
                        modifier = Modifier.fillMaxWidth(),
                        label = "粘贴 Cookie 或账号 JSON",
                        useLabelAsPlaceholder = true,
                        cornerRadius = 16.dp,
                        colors = TextFieldDefaults.textFieldColors(
                            backgroundColor = MiuixTheme.colorScheme.secondaryContainer,
                            labelColor = MiuixTheme.colorScheme.onSecondaryContainer,
                            borderColor = MiuixTheme.colorScheme.primary,
                        ),
                        minLines = 4,
                        maxLines = 6,
                    )
                    Button(
                        onClick = onImportCookie,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !busy && cookieInput.isNotBlank(),
                    ) { Text(if (busy) "验证中…" else "登录") }
                }
            }
            message?.let {
                Text(it, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }
    }
}

@Composable
private fun NativeMineRelationScreen(mid: Long, fans: Boolean) {
    val repository = remember { AccountRepository() }
    var users by remember { mutableStateOf<List<BiliRelationUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(mid, fans) {
        loading = true
        error = null
        try {
            users = repository.loadRelations(mid, fans)
        } catch (e: Exception) {
            error = e.message ?: "加载失败"
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            loading -> Text("正在加载…")
            error != null -> Text("加载失败：${error.orEmpty()}", color = MiuixTheme.colorScheme.error)
            users.isEmpty() -> Text("暂无数据")
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(users, key = { it.mid }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = item.face,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Text(item.name, style = MiuixTheme.textStyles.body1)
                                if (item.sign.isNotBlank()) Text(
                                    item.sign,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                Text(
                                    "UID：${item.mid}",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
