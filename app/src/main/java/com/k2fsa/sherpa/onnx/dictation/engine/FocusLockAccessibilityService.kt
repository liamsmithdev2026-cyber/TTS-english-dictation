package com.k2fsa.sherpa.onnx.dictation.engine

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.ActivityManager
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.k2fsa.sherpa.onnx.MainActivity

/**
 * 背词专注锁机无障碍服务（三重拉回 + 看门狗 + TYPE_ACCESSIBILITY_OVERLAY 全屏拦截盾牌）
 * - 未背词时 isLocking == false，首行纳秒级直退，0 耗电 0 干扰；
 * - 锁机中离开背词页：立即尝试三通道自动拉回（moveTaskToFront / PendingIntent BAL / startActivity）；
 * - 若 450ms 后仍未回到前台（如小米未开「后台弹出界面」或停在多任务页），立即盖上无障碍原生全屏盾牌，
 *   无需额外悬浮窗权限且 100% 穿透 ROM 拦截。
 */
class FocusLockAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile private var lastPullBackElapsedMs = 0L
    @Volatile private var lastToastElapsedMs = 0L
    @Volatile private var permissionJumpGraceUntilMs = 0L

    private var shieldView: View? = null
    private var shieldSessionTextView: TextView? = null

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            if (!FocusLockManager.isLocking || FocusLockManager.isAppInForeground) {
                removeBlockingShieldOverlay()
                return
            }
            if (!isScreenInteractive()) {
                removeBlockingShieldOverlay()
                return
            }
            val now = SystemClock.elapsedRealtime()
            if (now < permissionJumpGraceUntilMs) {
                removeBlockingShieldOverlay()
                mainHandler.postDelayed(this, 1200L)
                return
            }

            val topPkg = resolveCurrentForegroundPackage(null)
            if (topPkg.isNotEmpty() && FocusLockManager.isSelfPackage(this@FocusLockAccessibilityService, topPkg)) {
                removeBlockingShieldOverlay()
                return
            }
            if (topPkg.isNotEmpty() && FocusLockManager.isWhitelistedPackage(this@FocusLockAccessibilityService, topPkg)) {
                removeBlockingShieldOverlay()
                mainHandler.postDelayed(this, 1200L)
                return
            }

            // 仍处于外部 App / 桌面 / 多任务中：立即盖上全屏拦截盾牌并补拉一次
            showBlockingShieldOverlay()
            if (now - lastPullBackElapsedMs >= 1100L) {
                lastPullBackElapsedMs = now
                bringWordAppToFront(showToast = false)
            }
            mainHandler.postDelayed(this, 1200L)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        // 代码级双保险注入 serviceInfo，杜绝 ROM 缓存旧 XML 导致 eventTypes 为 0
        runCatching {
            val info = (serviceInfo ?: AccessibilityServiceInfo()).apply {
                eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                    AccessibilityEvent.TYPE_WINDOWS_CHANGED
                feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
                flags = flags or AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
                notificationTimeout = 80L
            }
            serviceInfo = info
        }
        FocusLockManager.onServiceBound(this)
    }

    fun onWordAppReturnedToForeground() {
        mainHandler.post {
            mainHandler.removeCallbacks(watchdogRunnable)
            removeBlockingShieldOverlay()
        }
    }

    fun onWordAppLeftForeground() {
        if (!FocusLockManager.isLocking) return
        if (!isScreenInteractive()) return
        if (SystemClock.elapsedRealtime() < permissionJumpGraceUntilMs) return
        triggerPullBackAndWatchdog()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // 1. 未背词时极速直退：零耗电、零干扰
        if (!FocusLockManager.isLocking) return
        val type = event?.eventType ?: return
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            type != AccessibilityEvent.TYPE_WINDOWS_CHANGED
        ) {
            return
        }

        // 2. 息屏状态放行，允许正常关屏休息
        if (!isScreenInteractive()) {
            onWordAppReturnedToForeground()
            return
        }

        if (SystemClock.elapsedRealtime() < permissionJumpGraceUntilMs) {
            return
        }

        val topPkg = resolveCurrentForegroundPackage(event)
        if (topPkg.isEmpty()) {
            if (!FocusLockManager.isAppInForeground) {
                triggerPullBackAndWatchdog()
            }
            return
        }

        // 回到背词 App 本身：立即撤掉盾牌和看门狗
        if (FocusLockManager.isSelfPackage(this, topPkg)) {
            onWordAppReturnedToForeground()
            return
        }

        // 来电、紧急拨号、输入法键盘、系统权限弹窗：放行
        if (FocusLockManager.isWhitelistedPackage(this, topPkg)) {
            return
        }

        // 状态栏/音量条过渡包：仅在背词 App 仍处前台时放行；离开前台后不放行
        if (FocusLockManager.isSystemTransitionPackage(topPkg) && FocusLockManager.isAppInForeground) {
            return
        }

        // 命中非白名单应用（桌面 / 多任务 / Spotify / 视频等）：拉回 + 启动看门狗
        triggerPullBackAndWatchdog()
    }

    private fun isScreenInteractive(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        return pm == null || pm.isInteractive
    }

    private fun resolveCurrentForegroundPackage(event: AccessibilityEvent?): String {
        val eventPkg = event?.packageName?.toString()?.trim().orEmpty()
        if (eventPkg.isNotEmpty() && !FocusLockManager.isSystemTransitionPackage(eventPkg)) {
            return eventPkg
        }

        val appWinPkg = runCatching {
            val allWins = windows.orEmpty()
            val focusedApp = allWins.firstOrNull {
                it.type == AccessibilityWindowInfo.TYPE_APPLICATION && it.isFocused
            }
            val candidate = focusedApp ?: allWins
                .filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
                .maxByOrNull { it.layer }
            candidate?.root?.packageName?.toString()?.trim().orEmpty()
        }.getOrDefault("")
        if (appWinPkg.isNotEmpty()) return appWinPkg

        val rootPkg = runCatching {
            rootInActiveWindow?.packageName?.toString()?.trim().orEmpty()
        }.getOrDefault("")
        if (rootPkg.isNotEmpty()) return rootPkg

        return eventPkg
    }

    private fun triggerPullBackAndWatchdog() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastPullBackElapsedMs >= 450L) {
            lastPullBackElapsedMs = now
            bringWordAppToFront(showToast = true)
        }
        mainHandler.removeCallbacks(watchdogRunnable)
        mainHandler.postDelayed(watchdogRunnable, 450L)
    }

    @Suppress("DEPRECATION")
    private fun bringWordAppToFront(showToast: Boolean) {
        // 通道 1：优先把现有背词任务栈直接提至前台（不重建页面、零闪屏）
        val taskId = FocusLockManager.mainTaskId
        if (taskId > 0) {
            runCatching {
                val am = getSystemService(ActivityManager::class.java)
                am?.moveTaskToFront(taskId, ActivityManager.MOVE_TASK_NO_USER_ACTION)
            }
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
        }

        // 通道 2：Android 14+ PendingIntent 显式声明允许后台拉起
        val launchedByPending = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val opts = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                val pi = PendingIntent.getActivity(
                    this,
                    10086,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                pi.send(this, 0, null, null, null, null, opts.toBundle())
                true
            } else {
                false
            }
        }.getOrDefault(false)

        // 通道 3：直接 startActivity 兜底
        if (!launchedByPending) {
            runCatching { startActivity(intent) }
        }

        if (showToast) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastToastElapsedMs >= 2500L) {
                lastToastElapsedMs = now
                mainHandler.post {
                    val label = FocusLockManager.activeSessionLabel.value.ifBlank { "当前单词" }
                    Toast.makeText(
                        applicationContext,
                        "专注锁机中：请先完成「$label」再切出手机",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    private fun showBlockingShieldOverlay() {
        val label = FocusLockManager.activeSessionLabel.value.ifBlank { "当前单词" }
        if (shieldView != null) {
            shieldSessionTextView?.text = "当前任务：$label"
            return
        }
        val wm = getSystemService(WindowManager::class.java) ?: return
        val isDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

        val bgColor = if (isDark) Color.parseColor("#F5121110") else Color.parseColor("#F5F7F4EE")
        val cardBg = if (isDark) Color.parseColor("#FF1C1A18") else Color.parseColor("#FFFFFFFF")
        val borderColor = if (isDark) Color.parseColor("#FF2E2B27") else Color.parseColor("#FFE4DED2")
        val inkColor = if (isDark) Color.parseColor("#FFF2EFE9") else Color.parseColor("#FF161513")
        val inkSec = if (isDark) Color.parseColor("#FF9E988E") else Color.parseColor("#FF6E6A63")
        val goldColor = if (isDark) Color.parseColor("#FFCFA04E") else Color.parseColor("#FFB88635")
        val greenColor = if (isDark) Color.parseColor("#FF4A9E74") else Color.parseColor("#FF2E6A4A")

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bgColor)
            setPadding(dp(24), dp(32), dp(24), dp(32))
            isClickable = true
            isFocusable = true
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), borderColor)
            }
            setPadding(dp(22), dp(26), dp(22), dp(22))
        }

        val badgeView = TextView(this).apply {
            text = "专注锁机已生效"
            setTextColor(goldColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(null, Typeface.BOLD)
            background = GradientDrawable().apply {
                setColor(if (isDark) Color.parseColor("#FF262015") else Color.parseColor("#FFF7EFE0"))
                cornerRadius = dp(999).toFloat()
                setStroke(dp(1), goldColor)
            }
            setPadding(dp(12), dp(4), dp(12), dp(4))
        }

        val titleView = TextView(this).apply {
            text = "专注背词锁机中"
            setTextColor(inkColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, dp(6))
        }

        val sessionView = TextView(this).apply {
            text = "当前任务：$label"
            setTextColor(inkSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(6))
        }
        shieldSessionTextView = sessionView

        val descView = TextView(this).apply {
            text = "本轮背词或听写完成后会自动解锁。请先回到背词页面完成当前进度。"
            setTextColor(inkSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(20))
        }

        val returnBtn = TextView(this).apply {
            text = "立即返回背单词"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(greenColor)
                cornerRadius = dp(999).toFloat()
            }
            setPadding(dp(20), dp(13), dp(20), dp(13))
            setOnClickListener {
                // 用户直接点击无障碍遮罩按钮属于前台交互，100% 穿透小米等 ROM 后台拉起拦截
                bringWordAppToFront(showToast = false)
            }
        }

        val permHintBtn = TextView(this).apply {
            text = "开启「后台弹出界面」实现无感自动秒拉回 ›"
            setTextColor(inkSec)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(16), dp(8), dp(4))
            setOnClickListener {
                // 给 15 秒缓冲让用户在系统权限页开启「后台弹出界面」
                permissionJumpGraceUntilMs = SystemClock.elapsedRealtime() + 15_000L
                removeBlockingShieldOverlay()
                FocusLockManager.openAppPermissionSettings(this@FocusLockAccessibilityService)
            }
        }

        card.addView(badgeView)
        card.addView(titleView)
        card.addView(sessionView)
        card.addView(descView)
        card.addView(
            returnBtn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        card.addView(permHintBtn)

        root.addView(
            card,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val added = runCatching {
            wm.addView(root, params)
            true
        }.getOrDefault(false)
        if (added) {
            shieldView = root
        }
    }

    private fun removeBlockingShieldOverlay() {
        val view = shieldView ?: return
        shieldView = null
        shieldSessionTextView = null
        runCatching {
            val wm = getSystemService(WindowManager::class.java)
            wm?.removeViewImmediate(view)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        mainHandler.removeCallbacks(watchdogRunnable)
        removeBlockingShieldOverlay()
        FocusLockManager.onServiceUnbound()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(watchdogRunnable)
        removeBlockingShieldOverlay()
        FocusLockManager.onServiceUnbound()
        super.onDestroy()
    }
}
