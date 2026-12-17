package com.k2fsa.sherpa.onnx.dictation.ui.screens

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat

private class GrammarWebJsBridge(
    private val onBackAction: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun goBack() {
        mainHandler.post {
            onBackAction()
        }
    }
}

/**
 * 基础英语知识 · 交互式英语语法基础全览（离线本地 HTML + 60fps SVG 动态时序）
 * - 支持左上角网页内原生返回钮（通过 AndroidGrammarBridge.goBack() 回调）与系统侧滑/物理返回键
 * - 自动适配状态栏/导航栏安全区并在退出时安全销毁 WebView
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BasicGrammarWebScreen(
    onBack: () -> Unit
) {
    val latestOnBack = rememberUpdatedState(onBack)
    val hostView = LocalView.current

    BackHandler {
        latestOnBack.value()
    }

    // 亮色语法页打开时临时确保状态栏图标为深色，离开时自动恢复原状
    DisposableEffect(hostView) {
        val window = (hostView.context as? Activity)?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, hostView) else null
        val prevLightStatusBars = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = true
        onDispose {
            if (prevLightStatusBars != null) {
                controller.isAppearanceLightStatusBars = prevLightStatusBars
            }
        }
    }

    val jsBridge = remember {
        GrammarWebJsBridge { latestOnBack.value() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFFFFFF))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(0xFFF5F7FA.toInt())
                    overScrollMode = View.OVER_SCROLL_NEVER
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)

                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = true
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        setSupportZoom(false)
                        builtInZoomControls = false
                        displayZoomControls = false
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        textZoom = 100
                    }

                    webViewClient = WebViewClient()
                    addJavascriptInterface(jsBridge, "AndroidGrammarBridge")
                    loadUrl("file:///android_asset/grammar_guide.html")
                }
            },
            onRelease = { webView ->
                runCatching {
                    webView.stopLoading()
                    webView.removeJavascriptInterface("AndroidGrammarBridge")
                    webView.loadUrl("about:blank")
                    webView.clearHistory()
                    webView.destroy()
                }
            }
        )
    }
}
