package com.k2fsa.sherpa.onnx.dictation.engine

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 可靠的 AudioTrack 阻塞式播放器：
 * 1. 短/中音频优先尝试 AudioTrack.MODE_STATIC（先 write 后 play），消除冷启动首遍起音与尾音截断；
 * 2. 正确识别 MODE_STATIC 构建后初始状态为 STATE_NO_STATIC_DATA，写满后才变为 STATE_INITIALIZED；
 * 3. 若设备/HAL 不支持或超出静态缓冲上限（> 1MB），自动无缝降级到 MODE_STREAM 兜底，杜绝彻底静音；
 * 4. 全程轮询硬件 playbackHeadPosition 等待真实发声完毕并预留 DAC 排空余量。
 */
internal object AudioTrackReliablePlayer {
    private const val TAG = "AudioTrackReliable"
    private const val MAX_STATIC_BUFFER_BYTES = 1024 * 1024 // 1MB 上限，兼容所有 Android 机型的 AudioFlinger 共享堆

    suspend fun playBlocking(
        rawSamples: FloatArray,
        sampleRate: Int,
        tailPadSeconds: Double = 0.16,
        onTrackCreated: suspend (AudioTrack) -> Unit,
        onTrackFinished: suspend (AudioTrack) -> Unit,
        shouldContinue: (AudioTrack) -> Boolean
    ) = withContext(Dispatchers.IO) {
        if (rawSamples.isEmpty() || sampleRate <= 0) return@withContext

        val safeSampleRate = if (sampleRate in 8000..192000) sampleRate else 22050
        val padSize = (safeSampleRate * tailPadSeconds).toInt().coerceAtLeast(0)
        val realFrames = rawSamples.size
        val samples = if (padSize > 0) {
            FloatArray(rawSamples.size + padSize).also {
                System.arraycopy(rawSamples, 0, it, 0, rawSamples.size)
            }
        } else {
            rawSamples
        }

        val minBufRaw = AudioTrack.getMinBufferSize(
            safeSampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        val minBuf = if (minBufRaw > 0) minBufRaw.coerceAtLeast(8192) else 8192
        val minFrames = (minBuf + 3) / 4
        val bufferedSamples = if (samples.size < minFrames) {
            FloatArray(minFrames).also { System.arraycopy(samples, 0, it, 0, samples.size) }
        } else {
            samples
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(safeSampleRate)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        var track: AudioTrack? = null
        var isStaticReady = false
        val staticBytes = bufferedSamples.size * 4

        // 1. 优先构建 MODE_STATIC（必须注意：MODE_STATIC 在 write() 前的状态是 STATE_NO_STATIC_DATA，不是 STATE_INITIALIZED！）
        if (staticBytes <= MAX_STATIC_BUFFER_BYTES) {
            val staticCandidate = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(audioAttributes)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(maxOf(minBuf, staticBytes))
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            }.getOrNull()

            if (staticCandidate != null && staticCandidate.state != AudioTrack.STATE_UNINITIALIZED) {
                val written = runCatching {
                    staticCandidate.write(bufferedSamples, 0, bufferedSamples.size, AudioTrack.WRITE_BLOCKING)
                }.getOrDefault(-1)

                if (written > 0 && staticCandidate.state == AudioTrack.STATE_INITIALIZED) {
                    track = staticCandidate
                    isStaticReady = true
                } else {
                    Log.w(TAG, "MODE_STATIC write/init failed (written=$written, state=${staticCandidate.state}), falling back to MODE_STREAM")
                    runCatching { staticCandidate.release() }
                }
            } else {
                Log.w(TAG, "MODE_STATIC build failed (state=${staticCandidate?.state}), falling back to MODE_STREAM")
                runCatching { staticCandidate?.release() }
            }
        }

        // 2. 自动兜底 MODE_STREAM（长音频或 OEM HAL 不支持静态浮点的情况）
        if (track == null) {
            val streamBufBytes = maxOf(minBuf * 2, 16384)
            val streamCandidate = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(audioAttributes)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(streamBufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            if (streamCandidate == null || streamCandidate.state != AudioTrack.STATE_INITIALIZED) {
                Log.e(TAG, "MODE_STREAM AudioTrack initialization failed, cannot play audio")
                runCatching { streamCandidate?.release() }
                return@withContext
            }
            track = streamCandidate
            isStaticReady = false
        }

        onTrackCreated(track)
        try {
            if (!shouldContinue(track)) return@withContext

            if (isStaticReady) {
                track.play()
            } else {
                track.play()
                val written = track.write(bufferedSamples, 0, bufferedSamples.size, AudioTrack.WRITE_BLOCKING)
                if (written < 0) {
                    Log.w(TAG, "MODE_STREAM write returned error code: $written")
                    return@withContext
                }
            }

            val expectedAudioMs = (samples.size.toLong() * 1000L) / safeSampleRate
            val maxWaitMs = expectedAudioMs + 2400L
            val startTime = System.currentTimeMillis()
            var lastHead = -1
            var lastProgressTime = startTime

            while (currentCoroutineContext()[Job]?.isActive == true &&
                shouldContinue(track) &&
                track.playState == AudioTrack.PLAYSTATE_PLAYING
            ) {
                val now = System.currentTimeMillis()
                if (now - startTime >= maxWaitMs) break

                val headPos = track.playbackHeadPosition
                if (headPos >= samples.size) {
                    break
                }
                if (headPos > lastHead) {
                    lastHead = headPos
                    lastProgressTime = now
                } else if (headPos >= realFrames && (now - lastProgressTime) > 220L) {
                    break
                }
                delay(15L)
            }

            // 留出 80ms 硬件 DAC 输出缓冲余量，确保最后一丝尾音完整播出
            if (shouldContinue(track)) {
                delay(80L)
            }
        } catch (e: Exception) {
            Log.e(TAG, "AudioTrack playback exception", e)
        } finally {
            withContext(NonCancellable) {
                onTrackFinished(track)
            }
            runCatching {
                if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    track.stop()
                }
                track.release()
            }
        }
    }
}
