package com.example.piliplus.nativeapp

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.piliplus.nativeapp.data.repository.BiliLoginRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun NativeCredentialLoginScreen(onLoginSuccess: () -> Unit) {
    val repository = remember { BiliLoginRepository() }
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf("password") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var countryCode by remember { mutableStateOf("86") }
    var smsCode by remember { mutableStateOf("") }
    var captchaKey by remember { mutableStateOf("") }
    var cooldown by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }

    LaunchedEffect(cooldown) {
        if (cooldown > 0) {
            delay(1000)
            cooldown -= 1
        }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { mode = "password"; message = "" }, modifier = Modifier.weight(1f)) { Text("密码登录") }
                Button(onClick = { mode = "sms"; message = "" }, modifier = Modifier.weight(1f)) { Text("短信登录") }
            }
            if (mode == "password") {
                BasicTextField(
                    value = username,
                    onValueChange = { username = it },
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    textStyle = MiuixTheme.textStyles.body1,
                    decorationBox = { inner -> if (username.isEmpty()) Text("手机号 / 邮箱"); inner() },
                )
                BasicTextField(
                    value = password,
                    onValueChange = { password = it },
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    textStyle = MiuixTheme.textStyles.body1,
                    decorationBox = { inner -> if (password.isEmpty()) Text("密码"); inner() },
                )
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            message = ""
                            try {
                                val result = repository.loginByPassword(username, password)
                                message = result.message
                                if (result.success) onLoginSuccess()
                            } catch (e: Exception) {
                                message = e.message ?: "密码登录失败"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && username.isNotBlank() && password.isNotBlank(),
                ) { Text(if (busy) "登录中…" else "登录") }
            } else {
                BasicTextField(
                    value = countryCode,
                    onValueChange = { countryCode = it.filter(Char::isDigit) },
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    textStyle = MiuixTheme.textStyles.body1,
                    decorationBox = { inner -> if (countryCode.isEmpty()) Text("国际区号，例如 86 / 81"); inner() },
                )
                BasicTextField(
                    value = phone,
                    onValueChange = { phone = it.filter(Char::isDigit) },
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    textStyle = MiuixTheme.textStyles.body1,
                    decorationBox = { inner -> if (phone.isEmpty()) Text("手机号"); inner() },
                )
                BasicTextField(
                    value = smsCode,
                    onValueChange = { smsCode = it.filter(Char::isDigit) },
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    textStyle = MiuixTheme.textStyles.body1,
                    decorationBox = { inner -> if (smsCode.isEmpty()) Text("短信验证码"); inner() },
                )
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            message = ""
                            try {
                                captchaKey = repository.sendSmsCode(phone, countryCode.toInt())
                                cooldown = 60
                                message = "验证码已发送"
                            } catch (e: Exception) {
                                message = e.message ?: "发送验证码失败"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && cooldown == 0 && phone.isNotBlank() && countryCode.isNotBlank(),
                ) { Text(if (cooldown > 0) "重新发送（" + cooldown + "s）" else "发送验证码") }
                Button(
                    onClick = {
                        scope.launch {
                            busy = true
                            message = ""
                            try {
                                val result = repository.loginBySms(phone, countryCode.toInt(), smsCode, captchaKey)
                                message = result.message
                                if (result.success) onLoginSuccess()
                            } catch (e: Exception) {
                                message = e.message ?: "短信登录失败"
                            } finally {
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && captchaKey.isNotBlank() && smsCode.isNotBlank() && countryCode.isNotBlank(),
                ) { Text(if (busy) "登录中…" else "登录") }
            }
            if (message.isNotBlank()) Text(message, style = MiuixTheme.textStyles.body2)
        }
    }
}
