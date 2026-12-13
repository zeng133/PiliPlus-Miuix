package com.example.piliplus.nativeapp

import android.content.Context

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import com.example.piliplus.nativeapp.data.model.PopularVideo
import com.example.piliplus.nativeapp.data.repository.PopularVideoRepository
import com.example.piliplus.nativeapp.data.repository.AccountRepository
import com.example.piliplus.nativeapp.data.repository.BiliUser
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.nav.core.navBackStackOf

private val HomeNavIcon: ImageVector = ImageVector.Builder(
    name = "Home", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(3f, 10f); lineTo(12f, 3f); lineTo(21f, 10f)
        lineTo(19f, 10f); lineTo(19f, 21f); lineTo(5f, 21f)
        lineTo(5f, 10f); close()
    }
}.build()

private val SettingsNavIcon: ImageVector = ImageVector.Builder(
    name = "Settings", defaultWidth = 24.dp, defaultHeight = 24.dp,
    viewportWidth = 24f, viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(10f, 2f); lineTo(14f, 2f); lineTo(14.7f, 5f)
        lineTo(17f, 6f); lineTo(20f, 4.5f); lineTo(22f, 8f)
        lineTo(19.5f, 10.5f); lineTo(19.5f, 13.5f); lineTo(22f, 16f)
        lineTo(20f, 19.5f); lineTo(17f, 18f); lineTo(14.7f, 19f)
        lineTo(14f, 22f); lineTo(10f, 22f); lineTo(9.3f, 19f)
        lineTo(7f, 18f); lineTo(4f, 19.5f); lineTo(2f, 16f)
        lineTo(4.5f, 13.5f); lineTo(4.5f, 10.5f); lineTo(2f, 8f)
        lineTo(4f, 4.5f); lineTo(7f, 6f); lineTo(9.3f, 5f); close()
    }
    path(fill = SolidColor(Color.Black)) {
        moveTo(12f, 8f); lineTo(16f, 12f); lineTo(12f, 16f)
        lineTo(8f, 12f); close()
    }
}.build()

private sealed interface AppRoute : NavKey {
    data object Root : AppRoute
    data object Search : AppRoute
    data class Video(val aid: Long, val bvid: String) : AppRoute
}

@Composable
fun PiliPlusMiuixApp() {
    val context = LocalContext.current
    val appearancePrefs = remember { context.getSharedPreferences("native_appearance", Context.MODE_PRIVATE) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val backStack = remember { navBackStackOf(AppRoute.Root) }
    var darkMode by remember { mutableStateOf(appearancePrefs.getBoolean("dark_mode", false)) }
    var mineSubPageTitle by remember { mutableStateOf<String?>(null) }
    var mineSubPageBack by remember { mutableStateOf<() -> Unit>({}) }
    val openVideo: (Long, String) -> Unit = { aid, bvid -> backStack.add(AppRoute.Video(aid, bvid)) }

    MiuixTheme(colors = if (darkMode) darkColorScheme() else lightColorScheme()) {
        val items = listOf(
            NavigationItem("首页", HomeNavIcon),
            NavigationItem("设置", SettingsNavIcon),
            NavigationItem("我的", SettingsNavIcon),
        )
        Scaffold(
            containerColor = MiuixTheme.colorScheme.surface,
            topBar = {
                val route = backStack.lastOrNull()
                val isMineSubPage = route == AppRoute.Root && selectedTab == 2 && mineSubPageTitle != null
                val isChild = route !is AppRoute.Root || isMineSubPage
                val title = when (route) {
                    AppRoute.Search -> "搜索"
                    is AppRoute.Video -> "视频详情"
                    else -> mineSubPageTitle ?: when (selectedTab) {
                        0 -> "推荐"
                        1 -> "设置"
                        else -> "我的"
                    }
                }
                SmallTopAppBar(
                    title = title,
                    navigationIcon = if (isChild) {
                        { BackNavigationIcon(onClick = {
                            if (route == AppRoute.Root && isMineSubPage) mineSubPageBack()
                            else if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                        }) }
                    } else ({ }),
                    actions = {
                        if (route == AppRoute.Root && selectedTab == 0) {
                            Button(onClick = { backStack.add(AppRoute.Search) }) { Text("搜索") }
                        }
                    },
                )
            },
            bottomBar = {
                if (backStack.lastOrNull() == AppRoute.Root && mineSubPageTitle == null) {
                    FloatingNavigationBar {
                        items.forEachIndexed { index, item ->
                            FloatingNavigationBarItem(
                                selected = selectedTab == index,
                                onClick = { selectedTab = index },
                                icon = item.icon,
                                label = item.label,
                            )
                        }
                    }
                }
            },
        ) { paddingValues ->
            Box(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
                NavDisplay(
                    backStack = backStack,
                    modifier = Modifier.fillMaxSize(),
                    onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                    transition = NavTransitions.MiuixDefault,
                    effects = NavDisplayEffects(
                        dimAmount = 0.5f,
                        blockInputDuringTransition = true,
                        backdropColor = MiuixTheme.colorScheme.surface,
                    ),
                ) {
                    entry<AppRoute.Root> {
                        MiuixPageSurface {
                            Box(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 8.dp)) {
                            when (selectedTab) {
                                0 -> NativeHomeScreen(onOpenVideo = openVideo, onOpenSearch = { backStack.add(AppRoute.Search) })
                                1 -> NativeSettingsScreen(
                                    darkMode = darkMode,
                                    onDarkModeChanged = {
                                        darkMode = it
                                        appearancePrefs.edit().putBoolean("dark_mode", it).apply()
                                    },
                                )
                                2 -> NativeMineScreen(
                                    active = true,
                                    onSubPageChanged = { title, back ->
                                        mineSubPageTitle = title
                                        mineSubPageBack = back
                                    },
                                )
                            }
                            }
                        }
                    }
                    entry<AppRoute.Search> {
                        MiuixPageSurface {
                            NativeSearchScreen(
                            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                            onOpenVideo = openVideo,
                            )
                        }
                    }
                    entry<AppRoute.Video> { video ->
                        MiuixPageSurface {
                            NativeVideoDetailScreen(
                            aid = video.aid,
                            bvid = video.bvid,
                            onBack = { if (backStack.size > 1) backStack.removeAt(backStack.lastIndex) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiuixPageSurface(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MiuixTheme.colorScheme.surface,
    ) {
        content()
    }
}

@Composable
private fun NativeHomeScreen(onOpenVideo: (Long, String) -> Unit, onOpenSearch: () -> Unit) {
    val repository = remember { PopularVideoRepository() }
    val scope = rememberCoroutineScope()
    var videos by remember { mutableStateOf<List<PopularVideo>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            try {
                videos = repository.load()
            } catch (exception: Exception) {
                error = exception.message ?: "加载失败"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when {
            loading && videos.isEmpty() -> Text("正在加载推荐内容…")
            error != null && videos.isEmpty() -> {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("加载失败", style = MiuixTheme.textStyles.title3)
                        Text(error.orEmpty(), style = MiuixTheme.textStyles.body2)
                        Button(onClick = { refresh() }) { Text("重试") }
                    }
                }
            }
            videos.isEmpty() -> Text("暂无内容")
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(videos, key = { it.aid }) { video ->
                    Card(modifier = Modifier.fillMaxWidth().clickable { onOpenVideo(video.aid, "") }) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Text(video.title, style = MiuixTheme.textStyles.body1)
                            Text(
                                listOf(video.owner, video.playCountText, video.durationText)
                                    .filter { it.isNotBlank() }.joinToString(" · "),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            }
        }
        if (error != null && videos.isNotEmpty()) {
            Text("刷新失败：${error.orEmpty()}", style = MiuixTheme.textStyles.body2)
        }
    }
}

@Composable
private fun NativeSettingsScreen(
    darkMode: Boolean,
    onDarkModeChanged: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("外观", style = MiuixTheme.textStyles.title3)
                Text(
                    if (darkMode) "当前：深色模式" else "当前：浅色模式",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Button(
                    onClick = { onDarkModeChanged(!darkMode) },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (darkMode) "切换到浅色模式" else "切换到深色模式")
                }
            }
        }
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("关于原生迁移", style = MiuixTheme.textStyles.title3)
                Text(
                    "已接入原生网络、热门视频和加密 Cookie 存储。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun NativeMineScreen(active: Boolean, onSubPageChanged: (String?, () -> Unit) -> Unit) {
    var relationPage by remember { mutableStateOf<Pair<Long, Boolean>?>(null) }
    LaunchedEffect(relationPage) {
        val page = relationPage
        if (page == null) onSubPageChanged(null) {}
        else onSubPageChanged(if (page.second) "粉丝" else "关注") { relationPage = null }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        // Keep the account section composed behind the relation page. This preserves
        // the verified BiliUser state when returning from following/follower lists.
        Column(
            modifier = if (relationPage == null) {
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            } else {
                Modifier.size(0.dp)
            },
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            NativeAccountSection(
                active = active && relationPage == null,
                onOpenRelation = { mid, fans -> relationPage = mid to fans },
            )
        }
        relationPage?.let { page ->
            NativeRelationScreen(
                mid = page.first,
                fans = page.second,
                onBack = { relationPage = null },
            )
        }
    }
}

@Composable
private fun NativeRelationScreen(mid: Long, fans: Boolean, onBack: () -> Unit) {
    val repository = remember { AccountRepository() }
    var users by remember { mutableStateOf<List<com.example.piliplus.nativeapp.data.repository.BiliRelationUser>>(emptyList()) }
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
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            loading -> Text("正在加载…")
            error != null -> Text("加载失败：${error.orEmpty()}")
            users.isEmpty() -> Text("暂无数据")
            else -> LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(users, key = { it.mid }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(model = item.face, contentDescription = null, modifier = Modifier.size(48.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(item.name, style = MiuixTheme.textStyles.body1)
                                if (item.sign.isNotBlank()) Text(item.sign, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                Text("UID：${item.mid}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeAccountSection(active: Boolean, onOpenRelation: (Long, Boolean) -> Unit) {
    val repository = remember { AccountRepository() }
    val scope = rememberCoroutineScope()
    var cookieInput by remember { mutableStateOf("") }
    var loginMethod by remember { mutableStateOf("password") }
    var user by remember { mutableStateOf<BiliUser?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    suspend fun verify() {
        busy = true
        message = null
        try {
            user = repository.verifyCurrentAccount()
            message = "账号验证成功"
        } catch (exception: Exception) {
            user = null
            message = exception.message ?: "验证失败"
        } finally {
            busy = false
        }
    }

    var initialVerifyDone by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (active && !initialVerifyDone) {
            initialVerifyDone = true
            if (repository.hasLoginCookies()) verify()
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Bilibili 账号", style = MiuixTheme.textStyles.title3)
            if (user != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AsyncImage(
                        model = user!!.face,
                        contentDescription = "用户头像",
                        modifier = Modifier.size(68.dp).clip(CircleShape),
                        contentScale = ContentScale.Crop,
                    )
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(user!!.name, style = MiuixTheme.textStyles.title2)
                        Text("UID：${user!!.mid}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        Text(
                            buildString {
                                append("Lv.${user!!.level}")
                                if (user!!.vip) append(" · 大会员")
                                if (user!!.vip && user!!.vipDueDate > 0L) {
                                    append(" · 有效期至 ")
                                    append(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA).format(java.util.Date(user!!.vipDueDate)))
                                }
                            },
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                if (user!!.officialDesc.isNotBlank()) Text(user!!.officialDesc, style = MiuixTheme.textStyles.body2)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("硬币 ${user!!.coin}")
                    Text("经验 ${user!!.currentExp}/${user!!.nextExp}")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Column(
                        modifier = Modifier.clickable { onOpenRelation(user!!.mid, false) }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(user!!.following.toString(), style = MiuixTheme.textStyles.title3)
                        Text("关注", style = MiuixTheme.textStyles.body2)
                    }
                    Column(
                        modifier = Modifier.clickable { onOpenRelation(user!!.mid, true) }.padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(user!!.followers.toString(), style = MiuixTheme.textStyles.title3)
                        Text("粉丝", style = MiuixTheme.textStyles.body2)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(user!!.dynamicCount.toString(), style = MiuixTheme.textStyles.title3)
                        Text("动态", style = MiuixTheme.textStyles.body2)
                    }
                }
                Button(
                    onClick = { scope.launch { verify() } },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                ) { Text(if (busy) "刷新中…" else "刷新账号信息") }
                Button(
                    onClick = {
                        repository.logout()
                        user = null
                        cookieInput = ""
                        message = "已退出登录并清除本地 Cookie"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                ) { Text("退出登录") }
            } else {
                Text("选择登录方式", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                val loginMethods = listOf("password" to "密码", "sms" to "短信", "qr" to "扫码", "cookie" to "Cookie")
                TabRow(
                    tabs = loginMethods.map { it.second },
                    selectedTabIndex = loginMethods.indexOfFirst { it.first == loginMethod }.coerceAtLeast(0),
                    onTabSelected = { index -> loginMethod = loginMethods[index].first },
                    modifier = Modifier.fillMaxWidth(),
                )
                when (loginMethod) {
                    "qr" -> NativeQrLoginScreen(
                        onBack = { loginMethod = "password" },
                        onLoginSuccess = { scope.launch { verify() } },
                    )
                    "password", "sms" -> NativeCredentialLoginScreen(
                        mode = loginMethod,
                        onLoginSuccess = { scope.launch { verify() } },
                    )
                    "cookie" -> {
                        Text("使用 Cookie 登录", style = MiuixTheme.textStyles.title3)
                        Text("使用 App 端 API 实现的功能可能不可用。", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        TextField(
                            value = cookieInput,
                            onValueChange = { cookieInput = it },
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
                            onClick = {
                                scope.launch {
                                    busy = true
                                    message = null
                                    try {
                                        repository.importCookie(cookieInput)
                                        verify()
                                        cookieInput = ""
                                    } catch (exception: Exception) {
                                        message = exception.message ?: "Cookie 导入失败"
                                        busy = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !busy && cookieInput.isNotBlank(),
                        ) { Text(if (busy) "验证中…" else "登录") }
                    }
                }
            }
            if (message != null) {
                Text(
                    message.orEmpty(),
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
