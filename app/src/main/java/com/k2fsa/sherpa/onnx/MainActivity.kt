package com.k2fsa.sherpa.onnx

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.k2fsa.sherpa.onnx.dictation.engine.ExternalTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.FocusLockManager
import com.k2fsa.sherpa.onnx.dictation.engine.SherpaTtsEngineManager
import com.k2fsa.sherpa.onnx.dictation.engine.StudyTimeTracker
import com.k2fsa.sherpa.onnx.dictation.engine.TtsPlaybackCoordinator
import com.k2fsa.sherpa.onnx.dictation.repository.GeneralSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.NetworkAudioSettingsRepository
import com.k2fsa.sherpa.onnx.dictation.repository.WordbookRepository
import com.k2fsa.sherpa.onnx.dictation.ui.MainScaffold
import com.k2fsa.sherpa.onnx.dictation.ui.theme.DictationAppTheme

class MainActivity : ComponentActivity() {

    private var lastImmersiveLocked: Boolean? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        // 首帧渲染前极速加载口音、模型能力画像与网络策略（< 2ms），保证首帧直接正确显示无需等待
        ExternalTtsEngineManager.preloadFast(applicationContext)
        NetworkAudioSettingsRepository.initialize(applicationContext)
        GeneralSettingsRepository.initialize(applicationContext)
        if (GeneralSettingsRepository.isFocusLockEnabled(applicationContext) &&
            !FocusLockManager.isServiceConnectedFlow.value
        ) {
            FocusLockManager.ensureAccessibilityEnabledSilently(applicationContext)
        }

        setContent {
            val repository = remember { WordbookRepository(applicationContext) }
            val isFocusLocking by FocusLockManager.isLockingFlow.collectAsState()
            LaunchedEffect(isFocusLocking) {
                applyFocusLockImmersiveMode(isFocusLocking)
            }
            DictationAppTheme {
                MainScaffold(repository = repository)
            }
        }
    }

    private fun applyFocusLockImmersiveMode(locked: Boolean, force: Boolean = false) {
        if (!force && lastImmersiveLocked == locked) return
        lastImmersiveLocked = locked
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (locked) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } else {
            // 必须先还原为 DEFAULT 行为再 show，否则 HyperOS 会继续把三大金刚键当瞬态浮层上报 0px Insets
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            controller.show(WindowInsetsCompat.Type.navigationBars())
            ViewCompat.requestApplyInsets(window.decorView)
            window.decorView.postDelayed({
                if (!FocusLockManager.isLocking) {
                    ViewCompat.requestApplyInsets(window.decorView)
                }
            }, 150L)
        }
    }

    override fun onResume() {
        super.onResume()
        StudyTimeTracker.setForegroundActive(applicationContext, true)
        FocusLockManager.onAppForegroundChanged(inForeground = true, taskId = taskId)
        applyFocusLockImmersiveMode(FocusLockManager.isLocking, force = true)
        if (GeneralSettingsRepository.isFocusLockEnabled(applicationContext) &&
            !FocusLockManager.isServiceConnectedFlow.value
        ) {
            FocusLockManager.ensureAccessibilityEnabledSilently(applicationContext)
        }
    }

    override fun onPause() {
        super.onPause()
        StudyTimeTracker.setForegroundActive(applicationContext, false)
        // 按多任务键或 Home 键第 1 毫秒立刻预警，不等 onStop()
        FocusLockManager.onAppPaused(taskId = taskId)
    }

    override fun onStop() {
        super.onStop()
        FocusLockManager.onAppForegroundChanged(inForeground = false, taskId = taskId)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && FocusLockManager.isLocking) {
            val navVisible = ViewCompat.getRootWindowInsets(window.decorView)
                ?.isVisible(WindowInsetsCompat.Type.navigationBars()) == true
            applyFocusLockImmersiveMode(true, force = navVisible)
        }
        FocusLockManager.onWindowFocusChanged(hasFocus, taskId)
    }

    override fun onDestroy() {
        FocusLockManager.stopLock()
        StudyTimeTracker.setForegroundActive(applicationContext, false)
        super.onDestroy()
        SherpaTtsEngineManager.stopPlayback()
        SherpaTtsEngineManager.release()
        TtsPlaybackCoordinator.release()
    }
}
