package com.example.dz

import androidx.compose.ui.window.ComposeUIViewController
import com.example.dz.core.di.startKoinIfNeeded
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform as NativePlatform

/** Debug builds sell through the fake store; release builds sell nothing until StoreKit is connected. */
@OptIn(ExperimentalNativeApi::class)
fun MainViewController() = ComposeUIViewController {
    startKoinIfNeeded(useFakeStore = NativePlatform.isDebugBinary)
    App()
}
