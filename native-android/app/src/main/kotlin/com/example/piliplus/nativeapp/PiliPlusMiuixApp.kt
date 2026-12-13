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
import com.example.piliplus.nativeapp.data.model.PopularVideo
import com.example.piliplus.nativeapp.data.repository.PopularVideoRepository
import kotlinx.coroutines.launch
import coil.compose.AsyncImage
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Surface
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.state.ToggleableState
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.VerticalSplit
import top.yukonga.miuix.kmp.icon.basic.Search
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.nav.core.navBackStackOf

private val HomeNavIcon = MiuixIcons.VerticalSplit
private val SettingsNavIcon = MiuixIcons.Settings
private val MineNavIcon = MiuixIcons.Contacts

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
            NavigationItem("我的", MineNavIcon),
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
                            IconButton(onClick = { backStack.add(AppRoute.Search) }) {
                                Icon(
                                    imageVector = MiuixIcons.Basic.Search,
                                    contentDescription = "搜索",
                                    tint = MiuixTheme.colorScheme.onBackground,
                                )
                            }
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
                                    onOpenSearch = { backStack.add(AppRoute.Search) },
                                    onOpenSettings = { selectedTab = 1 },
                                    onToggleTheme = {
                                        darkMode = !darkMode
                                        appearancePrefs.edit().putBoolean("dark_mode", darkMode).apply()
                                    },
                                    onOpenVideo = openVideo,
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
    val context = LocalContext.current
    val minePreferences = remember {
        context.getSharedPreferences("native_mine", Context.MODE_PRIVATE)
    }
    var visibleMineSections by remember {
        mutableStateOf(
            minePreferences.getString("sections", "FAVORITES")
                .orEmpty()
                .split(",")
                .mapNotNull { name -> com.example.piliplus.nativeapp.data.repository.MineSectionKey.values().firstOrNull { it.name == name } }
                .distinct()
                .ifEmpty { listOf(com.example.piliplus.nativeapp.data.repository.MineSectionKey.FAVORITES) },
        )
    }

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
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("我的页卡片", style = MiuixTheme.textStyles.title3)
                Text(
                    "选择要在「我的」页面展示的预览区，默认只显示我的收藏。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                com.example.piliplus.nativeapp.data.repository.MineSectionKey.values().forEach { section ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clickable {
                                val next = if (section in visibleMineSections) {
                                    visibleMineSections.filterNot { it == section }
                                } else {
                                    visibleMineSections + section
                                }.ifEmpty {
                                    listOf(com.example.piliplus.nativeapp.data.repository.MineSectionKey.FAVORITES)
                                }
                                visibleMineSections = next
                                minePreferences.edit()
                                    .putString("sections", next.joinToString(",") { it.name })
                                    .apply()
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(section.title, modifier = Modifier.weight(1f))
                        Checkbox(
                            state = if (section in visibleMineSections) ToggleableState.On else ToggleableState.Off,
                            onClick = {
                                val next = if (section in visibleMineSections) {
                                    visibleMineSections.filterNot { it == section }
                                } else {
                                    visibleMineSections + section
                                }.ifEmpty {
                                    listOf(com.example.piliplus.nativeapp.data.repository.MineSectionKey.FAVORITES)
                                }
                                visibleMineSections = next
                                minePreferences.edit()
                                    .putString("sections", next.joinToString(",") { it.name })
                                    .apply()
                            },
                        )
                    }
                }
                Button(
                    onClick = {
                        visibleMineSections = listOf(
                            com.example.piliplus.nativeapp.data.repository.MineSectionKey.FAVORITES,
                        )
                        minePreferences.edit().putString("sections", "FAVORITES").apply()
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("恢复原版默认布局") }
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

