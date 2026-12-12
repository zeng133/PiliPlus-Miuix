package com.example.piliplus.nativeapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme

private val HomeNavIcon: ImageVector = ImageVector.Builder(
    name = "Home",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(3f, 10f)
        lineTo(12f, 3f)
        lineTo(21f, 10f)
        lineTo(19f, 10f)
        lineTo(19f, 21f)
        lineTo(5f, 21f)
        lineTo(5f, 10f)
        close()
    }
}.build()

private val SettingsNavIcon: ImageVector = ImageVector.Builder(
    name = "Settings",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(10f, 2f)
        lineTo(14f, 2f)
        lineTo(14.7f, 5f)
        lineTo(17f, 6f)
        lineTo(20f, 4.5f)
        lineTo(22f, 8f)
        lineTo(19.5f, 10.5f)
        lineTo(19.5f, 13.5f)
        lineTo(22f, 16f)
        lineTo(20f, 19.5f)
        lineTo(17f, 18f)
        lineTo(14.7f, 19f)
        lineTo(14f, 22f)
        lineTo(10f, 22f)
        lineTo(9.3f, 19f)
        lineTo(7f, 18f)
        lineTo(4f, 19.5f)
        lineTo(2f, 16f)
        lineTo(4.5f, 13.5f)
        lineTo(4.5f, 10.5f)
        lineTo(2f, 8f)
        lineTo(4f, 4.5f)
        lineTo(7f, 6f)
        lineTo(9.3f, 5f)
        close()
    }
    path(fill = SolidColor(Color.Black)) {
        moveTo(12f, 8f)
        lineTo(16f, 12f)
        lineTo(12f, 16f)
        lineTo(8f, 12f)
        close()
    }
}.build()

private enum class NativeTab(val label: String) {
    Home("首页"),
    Settings("设置"),
}

@Composable
fun PiliPlusMiuixApp() {
    var selectedTab by remember { mutableIntStateOf(0) }
    var darkMode by remember { mutableStateOf(false) }

    MiuixTheme(
        colors = if (darkMode) darkColorScheme() else lightColorScheme(),
    ) {
        val items = listOf(
            NavigationItem(NativeTab.Home.label, HomeNavIcon),
            NavigationItem(NativeTab.Settings.label, SettingsNavIcon),
        )

        Scaffold(
            bottomBar = {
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
            },
        ) { paddingValues ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                when (selectedTab) {
                    0 -> NativeHomeScreen()
                    else -> NativeSettingsScreen(
                        darkMode = darkMode,
                        onDarkModeChanged = { darkMode = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun NativeHomeScreen() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "PiliPlus",
            style = MiuixTheme.textStyles.title1,
        )
        Text(
            text = "原生版迁移预览",
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("原生界面基础已建立", style = MiuixTheme.textStyles.title3)
                Text(
                    "当前使用 Kotlin、Jetpack Compose 和官方 Miuix 组件。原 Flutter 业务功能将在后续阶段逐项迁移。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        Text("迁移模块", style = MiuixTheme.textStyles.title2)
        val modules = listOf("推荐与分区", "搜索与筛选", "视频详情与评论", "播放器与弹幕", "账号与登录", "收藏、历史与稍后再看")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(modules) { module ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(module, style = MiuixTheme.textStyles.body1)
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeSettingsScreen(
    darkMode: Boolean,
    onDarkModeChanged: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("设置", style = MiuixTheme.textStyles.title1)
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
                    "本分支用于逐步替换 Flutter。旧版保留在 main 分支，迁移完成并验证功能后再考虑切换。",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}
