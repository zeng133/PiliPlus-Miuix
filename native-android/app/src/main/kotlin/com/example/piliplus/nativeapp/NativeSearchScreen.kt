package com.example.piliplus.nativeapp

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.SearchHotWord
import com.example.piliplus.nativeapp.data.repository.SearchRepository
import com.example.piliplus.nativeapp.data.repository.SearchSuggestion
import com.example.piliplus.nativeapp.data.repository.SearchVideoItem
import com.example.piliplus.nativeapp.data.repository.SearchUserItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Clear
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NativeSearchScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { SearchRepository() }
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("native_search", Context.MODE_PRIVATE) }
    var keyword by remember { mutableStateOf("") }
    var hot by remember { mutableStateOf<List<SearchHotWord>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<SearchSuggestion>>(emptyList()) }
    var results by remember { mutableStateOf<List<SearchVideoItem>?>(null) }
    var userResults by remember { mutableStateOf<List<SearchUserItem>?>(null) }
    var searchMode by remember { mutableStateOf("video") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var history by remember { mutableStateOf(prefs.getStringSet("history", emptySet()).orEmpty().toList()) }

    LaunchedEffect(Unit) {
        try { hot = repository.loadTrending() } catch (e: Exception) { error = e.message }
    }
    LaunchedEffect(keyword, results, userResults) {
        if (keyword.isBlank() || results != null || userResults != null) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(200)
        try { suggestions = repository.suggest(keyword) } catch (_: Exception) { suggestions = emptyList() }
    }

    fun submit(value: String = keyword) {
        val q = value.trim()
        if (q.isEmpty()) return
        keyword = q
        val next = (listOf(q) + history.filterNot { it == q }).take(20)
        history = next
        prefs.edit().putStringSet("history", next.toSet()).apply()
        suggestions = emptyList()
        loading = true
        error = null
        results = null
        userResults = null
        scope.launch {
            try {
                if (searchMode == "user") userResults = repository.searchUsers(q)
                else results = repository.searchVideos(q)
            } catch (e: Exception) {
                error = e.message ?: "搜索失败"
            } finally {
                loading = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Original PiliPlus search app bar: back arrow, expanding search field, clear and submit actions.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                    contentDescription = "返回",
                    tint = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.size(24.dp),
                )
            }
            TextField(
                value = keyword,
                onValueChange = {
                    keyword = it
                    results = null
                    userResults = null
                    error = null
                },
                modifier = Modifier.weight(1f),
                label = "搜索",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            IconButton(
                onClick = {
                    if (keyword.isNotEmpty()) {
                        keyword = ""
                        results = null
                        userResults = null
                        suggestions = emptyList()
                        error = null
                    } else onBack()
                },
            ) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Clear),
                    contentDescription = "清空",
                    tint = MiuixTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = { submit() }, enabled = keyword.isNotBlank() && !loading) {
                Icon(
                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                    contentDescription = "搜索",
                    tint = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = { searchMode = "video"; results = null; userResults = null },
            ) { Text(if (searchMode == "video") "视频 ✓" else "视频") }
            Button(
                onClick = { searchMode = "user"; results = null; userResults = null },
            ) { Text(if (searchMode == "user") "用户 ✓" else "用户") }
        }

        when {
            loading -> Text("正在搜索…", modifier = Modifier.padding(horizontal = 16.dp))
            error != null -> Text("加载失败：${error.orEmpty()}", modifier = Modifier.padding(horizontal = 16.dp), color = MiuixTheme.colorScheme.error)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (userResults != null) {
                items(userResults!!, key = { it.mid }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AsyncImage(model = item.face, contentDescription = null, modifier = Modifier.size(54.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(item.name, style = MiuixTheme.textStyles.body1, fontWeight = FontWeight.Medium)
                                Text("UID ${item.mid} · 粉丝 ${item.fans} · 视频 ${item.videos}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                if (item.sign.isNotBlank()) Text(item.sign, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 2)
                                if (item.verify.isNotBlank()) Text(item.verify, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            } else if (results != null) {
                items(results!!, key = { if (it.aid != 0L) it.aid else it.bvid.hashCode().toLong() }) { item ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AsyncImage(model = item.cover, contentDescription = null, modifier = Modifier.weight(0.38f))
                            Column(modifier = Modifier.weight(0.62f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title, style = MiuixTheme.textStyles.body1, fontWeight = FontWeight.Medium)
                                Text(item.author + " · " + item.play + " · " + item.duration, style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                        }
                    }
                }
            } else if (suggestions.isNotEmpty()) {
                items(suggestions, key = { it.term }) { item ->
                    Text(
                        item.display,
                        modifier = Modifier.fillMaxWidth().clickable { submit(item.term) }.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            } else {
                if (hot.isNotEmpty()) {
                    item {
                        Text(
                            "大家都在搜",
                            modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp),
                            style = MiuixTheme.textStyles.title3,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    items(hot.chunked(2), key = { it.joinToString("|") { word -> word.keyword } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { word ->
                                Text(
                                    word.showName,
                                    modifier = Modifier.weight(1f).clickable { submit(word.keyword) }.padding(horizontal = 6.dp, vertical = 8.dp),
                                    maxLines = 1,
                                )
                            }
                            if (pair.size == 1) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (history.isNotEmpty()) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 18.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("搜索历史", style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.Bold)
                            Button(onClick = {
                                history = emptyList()
                                prefs.edit().remove("history").apply()
                            }) { Text("清空") }
                        }
                    }
                    items(history, key = { it }) { item ->
                        Text(
                            item,
                            modifier = Modifier.fillMaxWidth().clickable { submit(item) }.padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}
