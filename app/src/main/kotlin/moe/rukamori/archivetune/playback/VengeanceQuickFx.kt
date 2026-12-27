package moe.rukamori.archivetune.playback

import android.media.audiofx.PresetReverb
import androidx.compose.runtime.Immutable

enum class VengeanceQuickFxPreset(
    val id: String,
    val speed: Float,
    val pitch: Float,
    val reverbPreset: Short,
    val bassStrength: Int,
) {
    NORMAL(
        id = "normal",
        speed = 1.0f,
        pitch = 1.0f,
        reverbPreset = PresetReverb.PRESET_NONE,
        bassStrength = 0,
    ),
    SLOWED_REVERB(
        id = "slowed_reverb",
        speed = 0.85f,
        pitch = 0.88f,
        reverbPreset = PresetReverb.PRESET_LARGEHALL,
        bassStrength = 300,
    ),
    NIGHTCORE(
        id = "nightcore",
        speed = 1.24f,
        pitch = 1.18f,
        reverbPreset = PresetReverb.PRESET_NONE,
        bassStrength = 0,
    ),
    BASS_AURA(
        id = "bass_aura",
        speed = 1.0f,
        pitch = 1.0f,
        reverbPreset = PresetReverb.PRESET_MEDIUMROOM,
        bassStrength = 700,
    ),
}

@Immutable
data class VengeanceQuickFxState(
    val presetId: String = VengeanceQuickFxPreset.NORMAL.id,
    val speed: Float = 1.0f,
    val pitch: Float = 1.0f,
    val reverbPreset: Short = PresetReverb.PRESET_NONE,
    val bassStrength: Int = 0,
) {
    val isActive: Boolean
        get() =
            presetId != VengeanceQuickFxPreset.NORMAL.id ||
                speed != 1.0f ||
                pitch != 1.0f ||
                reverbPreset != PresetReverb.PRESET_NONE ||
                bassStrength > 0
}
