package com.k2fsa.sherpa.onnx

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.remember
import androidx.core.view.WindowCompat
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

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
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
            DictationAppTheme {
                MainScaffold(repository = repository)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        StudyTimeTracker.setForegroundActive(applicationContext, true)
        FocusLockManager.onAppForegroundChanged(inForeground = true, taskId = taskId)
        if (GeneralSettingsRepository.isFocusLockEnabled(applicationContext) &&
            !FocusLockManager.isServiceConnectedFlow.value
        ) {
            FocusLockManager.ensureAccessibilityEnabledSilently(applicationContext)
        }
    }

    override fun onPause() {
        super.onPause()
        StudyTimeTracker.setForegroundActive(applicationContext, false)
    }

    override fun onStop() {
        super.onStop()
        FocusLockManager.onAppForegroundChanged(inForeground = false, taskId = taskId)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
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
