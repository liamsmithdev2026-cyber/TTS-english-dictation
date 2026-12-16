package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import com.k2fsa.sherpa.onnx.dictation.repository.GeneralSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 背词专注锁机内存协调单例：
 * - isLocking 仅驻留进程内存，App 销毁或重启自动归零，绝不会出现锁死手机事故；
 * - 未背词时 isLocking == false，无障碍事件回调纳秒级直退，零耗电零干扰。
 */
object FocusLockManager {

    @Volatile
    var isLocking: Boolean = false
        private set

    private val _isLockingFlow = MutableStateFlow(false)
    val isLockingFlow: StateFlow<Boolean> = _isLockingFlow.asStateFlow()

    private val _isServiceConnectedFlow = MutableStateFlow(false)
    val isServiceConnectedFlow: StateFlow<Boolean> = _isServiceConnectedFlow.asStateFlow()

    private val _activeSessionLabel = MutableStateFlow("")
    val activeSessionLabel: StateFlow<String> = _activeSessionLabel.asStateFlow()

    @Volatile
    private var cachedImePackages: Set<String> = emptySet()

    @Volatile
    private var lastImeRefreshElapsedMs: Long = 0L

    fun onServiceConnected(connected: Boolean) {
        _isServiceConnectedFlow.value = connected
        if (!connected) {
            stopLock()
        }
    }

    fun startLock(context: Context, sessionLabel: String) {
        val appCtx = context.applicationContext
        if (!GeneralSettingsRepository.isFocusLockEnabled(appCtx) || !isAccessibilityServiceEnabled(appCtx)) {
            stopLock()
            return
        }
        val label = sessionLabel.trim().ifBlank { "当前单词" }
        _activeSessionLabel.value = label
        isLocking = true
        _isLockingFlow.value = true
    }

    fun stopLock() {
        isLocking = false
        _isLockingFlow.value = false
        _activeSessionLabel.value = ""
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (_isServiceConnectedFlow.value) return true
        val appCtx = context.applicationContext
        val enabledRaw = runCatching {
            Settings.Secure.getString(
                appCtx.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            )
        }.getOrNull().orEmpty()
        if (enabledRaw.isBlank()) return false

        val expectedPkg = appCtx.packageName
        val expectedClass = FocusLockAccessibilityService::class.java.name
        val shortClass = expectedClass.removePrefix(expectedPkg)

        return enabledRaw.split(':').any { token ->
            val trimmed = token.trim()
            if (trimmed.isEmpty()) return@any false
            val cn = ComponentName.unflattenFromString(trimmed)
            if (cn != null) {
                cn.packageName == expectedPkg &&
                    (cn.className == expectedClass || cn.className == shortClass || cn.shortClassName == shortClass)
            } else {
                trimmed.equals("$expectedPkg/$expectedClass", ignoreCase = true) ||
                    trimmed.equals("$expectedPkg/$shortClass", ignoreCase = true)
            }
        }
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val opened = runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!opened) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_SETTINGS).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }

    fun isWhitelistedPackage(context: Context, pkg: String): Boolean {
        val lower = pkg.trim().lowercase()
        if (lower.isEmpty()) return true
        val selfPkg = context.packageName.lowercase()
        if (lower == selfPkg || lower == "com.k2fsa.sherpa.onnx") return true

        if (lower == "com.android.systemui" ||
            lower == "android" ||
            lower == "com.android.permissioncontroller" ||
            lower == "com.google.android.permissioncontroller"
        ) {
            return true
        }

        // 紧急通话、来电界面与拨号器永远放行
        if (lower.contains("incallui") ||
            lower.contains("dialer") ||
            lower.contains("telecom") ||
            lower.contains("phone") ||
            lower.contains("emergency")
        ) {
            return true
        }

        // 动态放行本机已启用输入法键盘包名（每 30 秒刷新一次，避免高频系统 IPC）
        val now = SystemClock.elapsedRealtime()
        if (cachedImePackages.isEmpty() || now - lastImeRefreshElapsedMs >= 30_000L) {
            lastImeRefreshElapsedMs = now
            val imePkgs = runCatching {
                val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                imm?.enabledInputMethodList
                    ?.mapNotNull { it.packageName?.trim()?.lowercase() }
                    ?.filter { it.isNotEmpty() }
                    ?.toSet()
                    ?: emptySet()
            }.getOrDefault(emptySet())
            if (imePkgs.isNotEmpty()) {
                cachedImePackages = imePkgs
            }
        }
        return lower in cachedImePackages
    }
}
