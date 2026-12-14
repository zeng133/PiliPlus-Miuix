package com.example.piliplus.nativeapp

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.state.ToggleableState

@Composable
internal fun NativeLogSettingsCard() {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("native_logging", Context.MODE_PRIVATE)
    }
    var enabled by remember { mutableStateOf(AppFileLogger.isEnabled()) }
    var status by remember {
        mutableStateOf(
            if (enabled) "正在写入日志文件" else "默认关闭，不会收集日志",
        )
    }

    fun enableLogging() {
        val success = AppFileLogger.enable(context)
        if (success) {
            preferences.edit().putBoolean("enabled", true).apply()
            enabled = true
            status = "正在写入 Download/PiliPlus-Miuix_logs"
            AppFileLogger.log("INFO", "Settings", "User enabled diagnostic logging")
            context.findPiliPlusActivity()?.sendPlayerCommand(
                "setLogEnabled",
                mapOf("enabled" to true),
            )
        } else {
            preferences.edit().putBoolean("enabled", false).apply()
            enabled = false
            status = "开启失败，请检查存储权限或 Downloads 目录"
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            enableLogging()
        } else {
            enabled = false
            status = "未授予存储权限，日志功能未开启"
        }
    }

    fun toggleLogging() {
        if (enabled) {
            AppFileLogger.disable(context)
            context.findPiliPlusActivity()?.sendPlayerCommand(
                "setLogEnabled",
                mapOf("enabled" to false),
            )
            preferences.edit().putBoolean("enabled", false).apply()
            enabled = false
            status = "日志记录已停止"
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            permissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            enableLogging()
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { toggleLogging() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("运行日志", style = MiuixTheme.textStyles.title3)
                    Text(
                        "记录应用、Flutter media_kit 和 MPV 播放器诊断信息",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Checkbox(
                    state = if (enabled) ToggleableState.On else ToggleableState.Off,
                    onClick = { toggleLogging() },
                )
            }
            Text(
                "保存位置：Download/PiliPlus-Miuix_logs",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                status,
                style = MiuixTheme.textStyles.body2,
                color = if (enabled) MiuixTheme.colorScheme.primary
                    else MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}
