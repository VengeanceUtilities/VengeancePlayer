package moe.rukamori.archivetune.playback

import android.media.audiofx.Visualizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import kotlin.math.hypot

/**
 * Tracks low-frequency FFT energy from the active playback audio session for
 * reactive cover aura and mini-player equalizer visuals.
 */
object VengeanceAudioBassAnalyzer {
    private val _bassLevel = MutableStateFlow(0f)
    val bassLevel: StateFlow<Float> = _bassLevel.asStateFlow()

    @Volatile
    private var visualizer: Visualizer? = null

    @Volatile
    private var attachedSessionId: Int? = null

    @Volatile
    private var requestedSessionId: Int? = null

    @Volatile
    private var isEnabled: Boolean = true

    @Volatile
    private var isPlaying: Boolean = false

    @Volatile
    private var smoothedBass: Float = 0f

    fun setEnabled(enabled: Boolean) {
        synchronized(this) {
            if (isEnabled == enabled) return
            isEnabled = enabled
            reconcileCaptureLocked()
        }
    }

    fun setPlaying(playing: Boolean) {
        synchronized(this) {
            if (isPlaying == playing) return
            isPlaying = playing
            reconcileCaptureLocked()
        }
    }

    fun attach(audioSessionId: Int) {
        synchronized(this) {
            if (audioSessionId <= 0) {
                releaseVisualizerLocked(clearRequestedSession = true)
                return
            }
            requestedSessionId = audioSessionId
            reconcileCaptureLocked()
        }
    }

    fun release() {
        synchronized(this) {
            releaseVisualizerLocked(clearRequestedSession = true)
        }
    }

    private fun reconcileCaptureLocked() {
        val sessionId = requestedSessionId
        if (!isEnabled || !isPlaying || sessionId == null || sessionId <= 0) {
            releaseVisualizerLocked(clearRequestedSession = false)
        } else {
            attachLocked(sessionId)
        }
    }

    private fun attachLocked(audioSessionId: Int) {
        if (attachedSessionId == audioSessionId && visualizer != null) {
            return
        }

        releaseVisualizerLocked(clearRequestedSession = false)
        try {
            attachedSessionId = audioSessionId
            val instance = Visualizer(audioSessionId)
            val maxCaptureSize = Visualizer.getCaptureSizeRange().getOrElse(1) { 512 }.coerceAtMost(512)
            instance.captureSize = maxCaptureSize
            instance.setDataCaptureListener(
                object : Visualizer.OnDataCaptureListener {
                    override fun onWaveFormDataCapture(
                        visualizer: Visualizer?,
                        waveform: ByteArray?,
                        samplingRate: Int,
                    ) = Unit

                    override fun onFftDataCapture(
                        visualizer: Visualizer?,
                        fft: ByteArray?,
                        samplingRate: Int,
                    ) {
                        if (!isEnabled || !isPlaying || fft == null || fft.size < 16) return
                        var energy = 0f
                        for (bin in 1..4) {
                            val idx = bin * 2
                            energy += hypot(fft[idx].toFloat(), fft[idx + 1].toFloat())
                        }
                        val normalized = (energy / 400f).coerceIn(0f, 1f)
                        val prev = smoothedBass
                        smoothedBass =
                            if (normalized > prev) {
                                prev + (normalized - prev) * 0.35f
                            } else {
                                prev + (normalized - prev) * 0.08f
                            }
                        _bassLevel.value = smoothedBass.coerceIn(0f, 1f)
                    }
                },
                Visualizer.getMaxCaptureRate() / 2,
                false,
                true,
            )
            instance.enabled = true
            visualizer = instance
        } catch (t: Throwable) {
            Timber.tag("VengeanceBass").d(t, "Visualizer unavailable for audio session %d", audioSessionId)
            releaseVisualizerLocked(clearRequestedSession = false)
        }
    }

    private fun releaseVisualizerLocked(clearRequestedSession: Boolean) {
        try {
            visualizer?.enabled = false
        } catch (_: Throwable) {
        }
        try {
            visualizer?.release()
        } catch (_: Throwable) {
        }
        visualizer = null
        attachedSessionId = null
        if (clearRequestedSession) {
            requestedSessionId = null
        }
        smoothedBass = 0f
        _bassLevel.value = 0f
    }
}
