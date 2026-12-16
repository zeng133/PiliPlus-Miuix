package com.example.piliplus.nativeapp

import android.content.Context
import androidx.activity.compose.BackHandler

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
import com.example.piliplus.nativeapp.data.repository.AccountRepository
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
    data class Following(val mid: Long) : AppRoute
    data class Fans(val mid: Long) : AppRoute
}

@Composable
fun PiliPlusMiuixApp() {
    val context = LocalContext.current
    val appearancePrefs = remember { context.getSharedPreferences("native_appearance", Context.MODE_PRIVATE) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val backStack = remember { navBackStackOf(AppRoute.Root) }
    val homeUiState = remember { NativeHomeUiState() }
    var darkMode by remember { mutableStateOf(appearancePrefs.getBoolean("dark_mode", false)) }
    val openVideo: (Long, String) -> Unit = { aid, bvid -> backStack.add(AppRoute.Video(aid, bvid)) }
    val openRelations: (Long, Boolean) -> Unit = { mid, fans ->
        if (fans) backStack.add(AppRoute.Fans(mid))
        else backStack.add(AppRoute.Following(mid))
    }

    BackHandler(enabled = backStack.lastOrNull() == AppRoute.Root && selectedTab != 0) {
        selectedTab = 0
    }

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
                // The video player draws its own PLPlayer-style in-player
                // header. Do not stack a second Scaffold app bar above it.
                if (route !is AppRoute.Video) {
                    if (route == AppRoute.Root && selectedTab == 0) {
                        NativeHomeTopBar(
                            user = AccountRepository().cachedCurrentUser(),
                            onOpenSearch = { backStack.add(AppRoute.Search) },
                            onOpenMine = { selectedTab = 2 },
                        )
                    } else {
                        val title = when (route) {
                            AppRoute.Search -> "搜索"
                            is AppRoute.Following -> "我的关注"
                            is AppRoute.Fans -> "我的粉丝"
                            else -> when (selectedTab) {
                                0 -> "首页"
                                1 -> "设置"
                                else -> "我的"
                            }
                        }
                        val isChild = route !is AppRoute.Root
                        SmallTopAppBar(
                            title = title,
                            navigationIcon = if (isChild) {
                                {
                                    BackNavigationIcon(onClick = {
                                        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                                    })
                                }
                            } else ({ }),
                        )
                    }
                }
            },
            bottomBar = {
                if (backStack.lastOrNull() == AppRoute.Root) {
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
                                // Exactly one bottom-tab page is composed at a time.
                                // Home feed data lives above the tab content, so switching
                                // to Mine cannot leave a full-size home layer underneath it.
                                when (selectedTab) {
                                    0 -> NativeHomeScreen(
                                        homeState = homeUiState,
                                        onOpenVideo = openVideo,
                                    )
                                    1 -> NativeSettingsScreen(
                                        darkMode = darkMode,
                                        onDarkModeChanged = {
                                            darkMode = it
                                            appearancePrefs.edit().putBoolean("dark_mode", it).apply()
                                        },
                                    )
                                    2 -> NativeMineScreen(
                                        active = true,
                                        onOpenRelations = openRelations,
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
                            onHome = {
                                while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
                                selectedTab = 0
                            },
                            )
                        }
                    }
                    entry<AppRoute.Following> { following ->
                        MiuixPageSurface {
                            NativeFollowingScreen(mid = following.mid)
                        }
                    }
                    entry<AppRoute.Fans> { fans ->
                        MiuixPageSurface {
                            NativeFansScreen(mid = fans.mid)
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
                .distinct(),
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
        NativeLogSettingsCard()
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
                            onClick = null,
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

