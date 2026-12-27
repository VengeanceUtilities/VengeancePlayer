package moe.rukamori.archivetune.ui.player

import android.media.audiofx.PresetReverb
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.playback.VengeanceQuickFxPreset
import moe.rukamori.archivetune.ui.vengeance.HelioxDesignTokens
import moe.rukamori.archivetune.ui.vengeance.UiSurfaceRole
import moe.rukamori.archivetune.ui.vengeance.helioxSurface
import java.util.Locale
import kotlin.math.roundToInt

private data class QuickFxUiPresetMeta(
    val preset: VengeanceQuickFxPreset,
    val title: String,
    val subtitle: String,
)

private val QuickFxPresetCards =
    listOf(
        QuickFxUiPresetMeta(
            preset = VengeanceQuickFxPreset.NORMAL,
            title = "Normal",
            subtitle = "1.0x • Flat DSP",
        ),
        QuickFxUiPresetMeta(
            preset = VengeanceQuickFxPreset.SLOWED_REVERB,
            title = "Slowed + Reverb",
            subtitle = "0.85x • Large Hall",
        ),
        QuickFxUiPresetMeta(
            preset = VengeanceQuickFxPreset.NIGHTCORE,
            title = "Sped Up / Nightcore",
            subtitle = "1.24x • Pitch +18%",
        ),
        QuickFxUiPresetMeta(
            preset = VengeanceQuickFxPreset.BASS_AURA,
            title = "Bass Aura",
            subtitle = "70% Sub-Bass • Room",
        ),
    )

private data class QuickFxReverbOption(
    val preset: Short,
    val label: String,
)

private val QuickFxReverbOptions =
    listOf(
        QuickFxReverbOption(PresetReverb.PRESET_NONE, "Off"),
        QuickFxReverbOption(PresetReverb.PRESET_SMALLROOM, "Room"),
        QuickFxReverbOption(PresetReverb.PRESET_LARGEHALL, "Hall"),
        QuickFxReverbOption(PresetReverb.PRESET_PLATE, "Plate"),
    )

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VengeanceQuickFxSheet(onDismiss: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val fxState by playerConnection.quickFxState.collectAsState()
    val haptic = LocalHapticFeedback.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp)
                    .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.bolt),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column {
                        Text(
                            text = "Quick-FX",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Real-time Media3 speed, pitch, reverb & bass",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(
                    onClick = {
                        HelioxPlayerHaptics.performScrubStart(haptic)
                        playerConnection.resetQuickFx()
                    },
                    enabled = fxState.isActive,
                ) {
                    Text("Reset")
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickFxPresetCards.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowItems.forEach { item ->
                            val selected = fxState.presetId == item.preset.id
                            val shape = RoundedCornerShape(HelioxDesignTokens.Radii.Small)
                            Surface(
                                shape = shape,
                                color =
                                    if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                                    },
                                border =
                                    BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color =
                                            if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                                            },
                                    ),
                                modifier =
                                    Modifier
                                        .weight(1f)
                                        .clip(shape)
                                        .helioxSurface(shape = shape, role = UiSurfaceRole.CARD)
                                        .clickable {
                                            HelioxPlayerHaptics.performPlayPause(haptic)
                                            playerConnection.applyQuickFxPreset(item.preset)
                                        },
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                        color =
                                            if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = item.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color =
                                            if (selected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Speed", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = String.format(Locale.US, "%.2fx", fxState.speed),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = fxState.speed.coerceIn(0.65f, 1.50f),
                    onValueChange = { nextSpeed ->
                        playerConnection.applyQuickFxCustom(
                            presetId = "custom",
                            speed = (nextSpeed * 20f).roundToInt() / 20f,
                            pitch = fxState.pitch,
                            reverbPreset = fxState.reverbPreset,
                            bassStrength = fxState.bassStrength,
                        )
                    },
                    valueRange = 0.65f..1.50f,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Pitch", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = String.format(Locale.US, "%.2fx", fxState.pitch),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = fxState.pitch.coerceIn(0.65f, 1.50f),
                    onValueChange = { nextPitch ->
                        playerConnection.applyQuickFxCustom(
                            presetId = "custom",
                            speed = fxState.speed,
                            pitch = (nextPitch * 20f).roundToInt() / 20f,
                            reverbPreset = fxState.reverbPreset,
                            bassStrength = fxState.bassStrength,
                        )
                    },
                    valueRange = 0.65f..1.50f,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Bass Aura", style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = "${((fxState.bassStrength / 1000f) * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = fxState.bassStrength.toFloat().coerceIn(0f, 1000f),
                    onValueChange = { nextBass ->
                        playerConnection.applyQuickFxCustom(
                            presetId = "custom",
                            speed = fxState.speed,
                            pitch = fxState.pitch,
                            reverbPreset = fxState.reverbPreset,
                            bassStrength = nextBass.roundToInt(),
                        )
                    },
                    valueRange = 0f..1000f,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Reverb space", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickFxReverbOptions.forEach { option ->
                        val active = fxState.reverbPreset == option.preset
                        FilterChip(
                            selected = active,
                            onClick = {
                                HelioxPlayerHaptics.performScrubStart(haptic)
                                playerConnection.applyQuickFxCustom(
                                    presetId = if (fxState.presetId == VengeanceQuickFxPreset.NORMAL.id) "custom" else fxState.presetId,
                                    speed = fxState.speed,
                                    pitch = fxState.pitch,
                                    reverbPreset = option.preset,
                                    bassStrength = fxState.bassStrength,
                                )
                            },
                            label = { Text(option.label) },
                            colors =
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}
