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
    private var smoothedBass: Float = 0f

    fun attach(audioSessionId: Int) {
        if (audioSessionId <= 0) {
            release()
            return
        }
        if (attachedSessionId == audioSessionId && visualizer != null) {
            return
        }

        release()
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
                        if (fft == null || fft.size < 16) return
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
            release()
        }
    }

    fun release() {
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
        smoothedBass = 0f
        _bassLevel.value = 0f
    }
}
