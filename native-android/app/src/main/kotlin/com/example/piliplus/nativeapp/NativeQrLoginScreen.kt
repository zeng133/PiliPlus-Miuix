package com.example.piliplus.nativeapp

import android.graphics.Bitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.piliplus.nativeapp.data.repository.BiliLoginRepository
import com.example.piliplus.nativeapp.data.repository.BiliQrCode
import com.example.piliplus.nativeapp.data.repository.BiliQrStatus
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NativeQrLoginScreen(
    onBack: () -> Unit,
    onLoginSuccess: () -> Unit,
) {
    val repository = remember { BiliLoginRepository() }
    var qr by remember { mutableStateOf<BiliQrCode?>(null) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("正在申请二维码…") }
    var loading by remember { mutableStateOf(false) }
    var refreshKey by remember { mutableStateOf(0) }

    LaunchedEffect(refreshKey) {
        loading = true
        qr = null
        qrBitmap = null
        status = "正在申请二维码…"
        try {
            val code = repository.createQrCode()
            qr = code
            val matrix = QRCodeWriter().encode(
                code.url,
                BarcodeFormat.QR_CODE,
                512,
                512,
                mapOf(EncodeHintType.MARGIN to 1),
            )
            val bitmap = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
            for (x in 0 until 512) {
                for (y in 0 until 512) {
                    bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                }
            }
            qrBitmap = bitmap
            status = "请使用哔哩哔哩官方 App 扫码"
            loading = false
            repeat(90) {
                delay(2000)
                when (repository.pollQrCode(code.authCode)) {
                    BiliQrStatus.WAITING -> status = "等待扫码…"
                    BiliQrStatus.SCANNED -> status = "已扫码，请在手机上确认"
                    BiliQrStatus.EXPIRED -> {
                        status = "二维码已过期，请刷新"
                        return@LaunchedEffect
                    }
                    BiliQrStatus.SUCCESS -> {
                        status = "登录成功，正在验证账号…"
                        onLoginSuccess()
                        return@LaunchedEffect
                    }
                }
            }
            if (status != "登录成功，正在验证账号…") status = "二维码已过期，请刷新"
        } catch (e: Exception) {
            status = e.message ?: "二维码登录失败"
        } finally {
            loading = false
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Button(onClick = onBack) { Text("返回") }
                Button(onClick = { refreshKey++ }, enabled = !loading) { Text("刷新二维码") }
            }
            Text("扫码登录", style = MiuixTheme.textStyles.title2)
            qrBitmap?.let {
                AsyncImage(
                    model = it,
                    contentDescription = "Bilibili 登录二维码",
                    modifier = Modifier.size(220.dp),
                )
            }
            Text(status, style = MiuixTheme.textStyles.body2)
            Text(
                "二维码有效期约 3 分钟。扫码确认后会自动保存登录凭证。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}
