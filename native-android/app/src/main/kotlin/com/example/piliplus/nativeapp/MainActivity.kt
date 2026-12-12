package com.example.piliplus.nativeapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.piliplus.nativeapp.data.account.BiliAccountManager

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        BiliAccountManager.initialize(applicationContext)
        setContent {
            PiliPlusMiuixApp()
        }
    }
}
