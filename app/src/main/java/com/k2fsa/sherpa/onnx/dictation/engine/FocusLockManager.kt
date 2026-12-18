package com.k2fsa.sherpa.onnx.dictation.engine

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import com.k2fsa.sherpa.onnx.dictation.repository.GeneralSettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * 背词专注锁机内存协调单例：
 * - isLocking 仅驻留进程内存，App 销毁或重启自动归零，绝不会出现锁死手机事故；
 * - 未背词时 isLocking == false，无障碍事件回调纳秒级直退，零耗电零干扰。
 */
object FocusLockManager {

    @Volatile
    var isLocking: Boolean = false
        private set

    @Volatile
    var isAppInForeground: Boolean = true
        private set

    @Volatile
    var mainTaskId: Int = -1
        private set

    @Volatile
    var hasWindowFocus: Boolean = true
        private set

    @Volatile
    private var activeServiceRef: WeakReference<FocusLockAccessibilityService>? = null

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

    const val ADB_GRANT_SECURE_SETTINGS_CMD =
        "adb shell pm grant com.k2fsa.sherpa.onnx android.permission.WRITE_SECURE_SETTINGS"

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var lastSilentEnableElapsedMs: Long = 0L

    fun hasWriteSecureSettingsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * 利用已授予的 WRITE_SECURE_SETTINGS 权限静默恢复并重新绑定无障碍服务：
     * - 正常关闭态：直接追加服务名并置 ACCESSIBILITY_ENABLED = 1；
     * - 小米“僵尸态”（系统列表里还留着名字但实际已断连）：先短暂摘除再重新写回，强制系统立刻重新 bindService。
     * 返回 true 表示服务已连接或已成功下发静默自启指令。
     */
    fun ensureAccessibilityEnabledSilently(
        context: Context,
        forceRebindIfDisconnected: Boolean = true
    ): Boolean {
        if (_isServiceConnectedFlow.value) return true
        val appCtx = context.applicationContext
        if (!hasWriteSecureSettingsPermission(appCtx)) return false

        val now = SystemClock.elapsedRealtime()
        if (now - lastSilentEnableElapsedMs < 1500L) {
            return isAccessibilityServiceEnabled(appCtx)
        }
        lastSilentEnableElapsedMs = now

        val expectedPkg = appCtx.packageName
        val expectedClass = FocusLockAccessibilityService::class.java.name
        val shortClass = expectedClass.removePrefix(expectedPkg)
        val fullServiceName = "$expectedPkg/$expectedClass"

        return runCatching {
            val resolver = appCtx.contentResolver
            val raw = Settings.Secure.getString(
                resolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ).orEmpty()

            val tokens = raw.split(':')
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            fun isOurToken(token: String): Boolean {
                val cn = ComponentName.unflattenFromString(token)
                return if (cn != null) {
                    cn.packageName == expectedPkg &&
                        (cn.className == expectedClass || cn.className == shortClass || cn.shortClassName == shortClass)
                } else {
                    token.equals(fullServiceName, ignoreCase = true) ||
                        token.equals("$expectedPkg/$shortClass", ignoreCase = true)
                }
            }

            val alreadyListed = tokens.any { isOurToken(it) }
            val otherTokens = tokens.filterNot { isOurToken(it) }
            val joinedWithUs = (otherTokens + fullServiceName).joinToString(":")

            if (alreadyListed && forceRebindIfDisconnected) {
                // 小米僵尸态热重启：先摘除自身写回，120ms 后再重新写入并拉起总开关，逼迫系统重新绑定
                Settings.Secure.putString(
                    resolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    otherTokens.joinToString(":")
                )
                mainHandler.postDelayed({
                    runCatching {
                        Settings.Secure.putString(
                            resolver,
                            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                            joinedWithUs
                        )
                        Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
                    }
                }, 120L)
            } else if (!alreadyListed) {
                Settings.Secure.putString(
                    resolver,
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                    joinedWithUs
                )
                Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            } else {
                Settings.Secure.putInt(resolver, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            }
            true
        }.getOrDefault(false)
    }

    fun onServiceBound(service: FocusLockAccessibilityService) {
        activeServiceRef = WeakReference(service)
        _isServiceConnectedFlow.value = true
        if (isLocking) {
            service.updateForegroundKeepAlive(true, _activeSessionLabel.value)
            service.updateEdgeTouchGuards(true)
            service.checkMiniWindowImmediately()
        }
    }

    fun onServiceUnbound() {
        activeServiceRef = null
        _isServiceConnectedFlow.value = false
        stopLock()
    }

    fun onAppForegroundChanged(inForeground: Boolean, taskId: Int = -1) {
        isAppInForeground = inForeground
        if (taskId > 0) {
            mainTaskId = taskId
        }
        val svc = activeServiceRef?.get()
        if (inForeground) {
            svc?.onWordAppReturnedToForeground()
        } else if (isLocking) {
            // 锁机中离开前台（Home / 多任务 / 切 App），立刻触发无障碍拉回与防漏网看门狗
            svc?.onWordAppLeftForeground()
        }
    }

    fun onAppPaused(taskId: Int = -1) {
        if (taskId > 0) {
            mainTaskId = taskId
        }
        if (isLocking) {
            activeServiceRef?.get()?.onWordAppPausedWhileLocking()
        }
    }

    fun onWindowFocusChanged(hasFocus: Boolean, taskId: Int = -1) {
        hasWindowFocus = hasFocus
        if (taskId > 0) {
            mainTaskId = taskId
        }
        val svc = activeServiceRef?.get() ?: return
        if (!hasFocus && isLocking) {
            // 小窗弹出或用户操作小窗时，Activity 未 onStop 但会立即失去窗口焦点 -> 触发小窗专项检测
            svc.onWindowFocusLostWhileLocking()
        } else if (hasFocus) {
            svc.onWordAppReturnedToForeground()
        }
    }

    fun startLock(context: Context, sessionLabel: String) {
        val appCtx = context.applicationContext
        if (!GeneralSettingsRepository.isFocusLockEnabled(appCtx)) {
            stopLock()
            return
        }
        val silentlyRestored = if (!_isServiceConnectedFlow.value) {
            ensureAccessibilityEnabledSilently(appCtx, forceRebindIfDisconnected = true)
        } else {
            true
        }
        if (!silentlyRestored && !isAccessibilityServiceEnabled(appCtx)) {
            stopLock()
            return
        }
        val label = sessionLabel.trim().ifBlank { "当前单词" }
        _activeSessionLabel.value = label
        isLocking = true
        _isLockingFlow.value = true
        BackgroundAudioBlocker.startBlocking(appCtx)
        activeServiceRef?.get()?.let { svc ->
            svc.updateForegroundKeepAlive(true, label)
            svc.updateEdgeTouchGuards(true)
            svc.checkMiniWindowImmediately()
        }
    }

    fun stopLock() {
        isLocking = false
        _isLockingFlow.value = false
        _activeSessionLabel.value = ""
        BackgroundAudioBlocker.stopBlocking()
        activeServiceRef?.get()?.let { svc ->
            svc.updateForegroundKeepAlive(false, "")
            svc.updateEdgeTouchGuards(false)
            svc.onWordAppReturnedToForeground()
        }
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

    /**
     * 直达本应用权限设置页（优先小米 MIUI / HyperOS 权限管理页，方便一键开启「后台弹出界面」）
     */
    fun openAppPermissionSettings(context: Context) {
        val pkg = context.packageName
        val miuiIntent = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            putExtra("extra_pkgname", pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val ok = runCatching {
            context.startActivity(miuiIntent)
            true
        }.getOrDefault(false)
        if (!ok) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", pkg, null)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                )
            }
        }
    }

    /**
     * 系统过渡层与系统浮层包名（状态栏、音量条、小米 systemui 插件、蓝牙/截屏/通知浮层等）：
     * 按音量键、调亮度、弹通知、连耳机时绝不误触锁机。
     */
    fun isSystemTransitionPackage(pkg: String): Boolean {
        val lower = pkg.trim().lowercase()
        if (lower.isEmpty()) return true
        return lower == "com.android.systemui" ||
            lower == "android" ||
            lower == "miui.systemui.plugin" ||
            lower == "com.miui.systemui" ||
            lower == "com.miui.notification" ||
            lower == "com.miui.screenshot" ||
            lower == "com.miui.audioeffect" ||
            lower == "com.miui.voiceassist" ||
            lower == "com.miui.miwallpaper" ||
            lower == "com.miui.securitycenter" ||
            lower == "com.miui.freeform" ||
            lower == "com.xiaomi.bluetooth" ||
            lower == "com.xiaomi.barrage" ||
            lower == "com.xiaomi.mirror" ||
            lower.contains("systemui") ||
            lower.contains("volume")
    }

    fun isLauncherPackage(pkg: String): Boolean {
        val lower = pkg.trim().lowercase()
        return lower == "com.miui.home" ||
            lower == "com.android.launcher" ||
            lower == "com.android.launcher3" ||
            lower.contains("launcher")
    }

    fun isRecentsOrOverviewClass(className: String?): Boolean {
        val lower = className?.trim()?.lowercase().orEmpty()
        if (lower.isEmpty()) return false
        return lower.contains("recents") ||
            lower.contains("overview") ||
            lower.contains("recentapp") ||
            lower.contains("taskstack")
    }

    fun isSelfPackage(context: Context, pkg: String): Boolean {
        val lower = pkg.trim().lowercase()
        val selfPkg = context.packageName.lowercase()
        return lower == selfPkg || lower == "com.k2fsa.sherpa.onnx"
    }

    /**
     * 绝对放行白名单：自身、系统权限弹窗、紧急通话/来电/拨号器、以及本机已启用输入法键盘。
     */
    fun isWhitelistedPackage(context: Context, pkg: String): Boolean {
        val lower = pkg.trim().lowercase()
        if (lower.isEmpty()) return false
        if (isSelfPackage(context, lower)) return true

        if (lower == "com.android.permissioncontroller" ||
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
