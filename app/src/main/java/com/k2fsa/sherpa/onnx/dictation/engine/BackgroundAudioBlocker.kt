package com.k2fsa.sherpa.onnx.dictation.engine

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent

/**
 * 背词期间后台音乐/视频声音静默封杀器：
 * 1. 独占 AUDIOFOCUS_GAIN + 被抢焦点瞬间反夺；
 * 2. 注册 AudioPlaybackCallback 实时捕获第三方 MUSIC/MOVIE 音频流（严格区分本 App 的 SPEECH 单词发音）；
 * 3. 下发显式 KEYCODE_MEDIA_PAUSE + 通用暂停广播，击穿无视焦点的播放器；
 * 4. 激活哑巴 MediaSession 吞掉蓝牙耳机/线控 Play 键，防止锁屏或背词时按耳机继续放歌；
 * 5. 通话/响铃自动放行，解锁后彻底释放音频焦点与 MediaSession，恢复正常听歌。
 */
object BackgroundAudioBlocker {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var isBlocking = false

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var lastSuppressElapsedMs = 0L

    private var audioFocusRequest: AudioFocusRequest? = null
    private var mediaSession: MediaSession? = null
    private var playbackCallback: AudioManager.AudioPlaybackCallback? = null

    private val mediaSessionReactivateRunnable = Runnable {
        if (isBlocking) {
            setDummyMediaSessionActive(true)
        }
    }

    private val reclaimRunnable = Runnable {
        if (!isBlocking) return@Runnable
        val ctx = appContext ?: return@Runnable
        suppressExternalAudioNow(ctx, forceDispatchPause = true)
    }

    private val periodicCheckRunnable = object : Runnable {
        override fun run() {
            if (!isBlocking) return
            val ctx = appContext ?: return
            val am = ctx.getSystemService(AudioManager::class.java)
            if (am != null && !isPhoneCallActive(am)) {
                val ownPlaying = isOwnWordTtsPlaying()
                if (!ownPlaying && am.isMusicActive) {
                    suppressExternalAudioNow(ctx, forceDispatchPause = true)
                }
            }
            // 仅在背词锁机期间每 1.5s 轻检一次（兜底不触发 callback 的顽固播放源）
            mainHandler.postDelayed(this, 1500L)
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (!isBlocking) return@OnAudioFocusChangeListener
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
        ) {
            val ctx = appContext ?: return@OnAudioFocusChangeListener
            val am = ctx.getSystemService(AudioManager::class.java)
            if (am != null && isPhoneCallActive(am)) return@OnAudioFocusChangeListener
            // 外部音乐/视频 App 试图抢回焦点（如通知栏点播放）：180ms 后强行反夺并压停
            mainHandler.removeCallbacks(reclaimRunnable)
            mainHandler.postDelayed(reclaimRunnable, 180L)
        }
    }

    fun startBlocking(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        mainHandler.post {
            val alreadyActive = isBlocking
            isBlocking = true
            if (!alreadyActive) {
                registerPlaybackMonitor(ctx)
                ensureDummyMediaSession(ctx)
            }
            // 立即静默压停当前正在播放的任何后台歌/视频
            suppressExternalAudioNow(ctx, forceDispatchPause = true)
            mainHandler.removeCallbacks(periodicCheckRunnable)
            mainHandler.postDelayed(periodicCheckRunnable, 1500L)
        }
    }

    fun stopBlocking() {
        mainHandler.post {
            if (!isBlocking && audioFocusRequest == null && mediaSession == null) return@post
            isBlocking = false
            mainHandler.removeCallbacks(reclaimRunnable)
            mainHandler.removeCallbacks(mediaSessionReactivateRunnable)
            mainHandler.removeCallbacks(periodicCheckRunnable)

            val ctx = appContext
            val am = ctx?.getSystemService(AudioManager::class.java)
            if (am != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    playbackCallback?.let { cb ->
                        runCatching { am.unregisterAudioPlaybackCallback(cb) }
                    }
                    audioFocusRequest?.let { req ->
                        runCatching { am.abandonAudioFocusRequest(req) }
                    }
                } else {
                    @Suppress("DEPRECATION")
                    runCatching { am.abandonAudioFocus(focusChangeListener) }
                }
            }
            playbackCallback = null
            audioFocusRequest = null
            releaseDummyMediaSession()
        }
    }

    private fun isPhoneCallActive(am: AudioManager): Boolean {
        val mode = am.mode
        return mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_IN_COMMUNICATION
    }

    private fun isOwnWordTtsPlaying(): Boolean {
        return ExternalTtsEngineManager.isPlayingAudio.value ||
            DictionaryAudioFallback.isPlayingAudio() ||
            AndroidSystemTtsFallback.isPlayingAudio()
    }

    private fun registerPlaybackMonitor(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (playbackCallback != null) return
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        val cb = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
                if (!isBlocking) return
                if (isPhoneCallActive(am)) return
                val list = configs.orEmpty()

                val hasExplicitExternalMusicOrVideo = list.any { cfg ->
                    val attrs = cfg.audioAttributes
                    val usage = attrs.usage
                    val content = attrs.contentType
                    val isMediaStream = usage == AudioAttributes.USAGE_MEDIA ||
                        usage == AudioAttributes.USAGE_GAME ||
                        usage == AudioAttributes.USAGE_UNKNOWN
                    val isNonSpeechContent = content == AudioAttributes.CONTENT_TYPE_MUSIC ||
                        content == AudioAttributes.CONTENT_TYPE_MOVIE ||
                        content == AudioAttributes.CONTENT_TYPE_SONIFICATION
                    isMediaStream && isNonSpeechContent
                }

                val hasUnknownMediaWhileTtsSilent = !isOwnWordTtsPlaying() && (
                    am.isMusicActive || list.any { cfg ->
                        val u = cfg.audioAttributes.usage
                        u == AudioAttributes.USAGE_MEDIA || u == AudioAttributes.USAGE_GAME
                    }
                )

                if (hasExplicitExternalMusicOrVideo || hasUnknownMediaWhileTtsSilent) {
                    suppressExternalAudioNow(ctx, forceDispatchPause = true)
                }
            }
        }
        playbackCallback = cb
        runCatching { am.registerAudioPlaybackCallback(cb, mainHandler) }
    }

    private fun suppressExternalAudioNow(ctx: Context, forceDispatchPause: Boolean) {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        if (isPhoneCallActive(am)) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastSuppressElapsedMs < 500L) return
        lastSuppressElapsedMs = now

        // 1. 临时关闭本 App 的哑巴 MediaSession，确保下方的 KEYCODE_MEDIA_PAUSE 直接打到后台音乐 App
        mainHandler.removeCallbacks(mediaSessionReactivateRunnable)
        setDummyMediaSessionActive(false)

        // 2. 强制请求独占音频焦点
        requestExclusiveFocus(am)

        // 3. 显式派发 PAUSE 媒体键 + 通用暂停广播（绝不发 PLAY_PAUSE 防止误唤醒）
        if (forceDispatchPause) {
            dispatchPauseKey(am, KeyEvent.KEYCODE_MEDIA_PAUSE)
            sendMusicPauseBroadcasts(ctx)
        }

        // 4. 320ms 后重新激活哑巴 MediaSession，拦截后续所有蓝牙耳机/线控 Play 按键
        mainHandler.postDelayed(mediaSessionReactivateRunnable, 320L)
    }

    private fun requestExclusiveFocus(am: AudioManager) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attrs)
                    .setWillPauseWhenDucked(false)
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    focusChangeListener,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN
                )
            }
        }
    }

    private fun dispatchPauseKey(am: AudioManager, keyCode: Int) {
        runCatching {
            val eventTime = SystemClock.uptimeMillis()
            am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0))
            am.dispatchMediaKeyEvent(KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0))
        }
    }

    private fun sendMusicPauseBroadcasts(ctx: Context) {
        runCatching {
            ctx.sendBroadcast(
                Intent("com.android.music.musicservicecommand").apply {
                    putExtra("command", "pause")
                }
            )
        }
        runCatching {
            ctx.sendBroadcast(Intent("com.android.music.musicservicecommand.pause"))
        }
    }

    private fun ensureDummyMediaSession(ctx: Context) {
        if (mediaSession != null) return
        runCatching {
            val session = MediaSession(ctx, "FocusLockMediaBlocker").apply {
                setCallback(
                    object : MediaSession.Callback() {
                        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                            // 吞掉所有蓝牙耳机/线控播放键，防止唤醒后台歌单
                            return isBlocking
                        }

                        override fun onPlay() {
                            // 静默吞掉
                        }
                    },
                    mainHandler
                )
                setPlaybackState(
                    PlaybackState.Builder()
                        .setActions(
                            PlaybackState.ACTION_PLAY or
                                PlaybackState.ACTION_PAUSE or
                                PlaybackState.ACTION_PLAY_PAUSE
                        )
                        .setState(PlaybackState.STATE_PAUSED, 0L, 0f)
                        .build()
                )
            }
            mediaSession = session
        }
    }

    private fun setDummyMediaSessionActive(active: Boolean) {
        runCatching { mediaSession?.isActive = active }
    }

    private fun releaseDummyMediaSession() {
        val session = mediaSession ?: return
        mediaSession = null
        runCatching {
            session.isActive = false
            session.release()
        }
    }
}
