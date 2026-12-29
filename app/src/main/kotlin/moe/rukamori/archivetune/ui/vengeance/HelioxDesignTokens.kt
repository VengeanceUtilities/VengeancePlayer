package moe.rukamori.archivetune.ui.vengeance

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.CustomThemeColorKey
import moe.rukamori.archivetune.constants.DarkModeKey
import moe.rukamori.archivetune.constants.DynamicThemeKey
import moe.rukamori.archivetune.constants.PureBlackKey
import moe.rukamori.archivetune.constants.RandomThemeOnStartupKey
import moe.rukamori.archivetune.constants.UiSurfaceStyle
import moe.rukamori.archivetune.ui.screens.settings.DarkMode
import moe.rukamori.archivetune.utils.dataStore

/**
 * Single source of truth for Heliox Player's dark-luxury surface colors,
 * corner radii, spacing, and Liquid Glass blur/stroke design tokens.
 */
object HelioxDesignTokens {
    object Colors {
        val DepthBackground = Color(0xFF07070D)
        val DepthSurfaceLowest = Color(0xFF0B0C14)
        val DepthCard = Color(0xFF10111A)
        val DepthContainer = Color(0xFF12121A)
        val DepthElevated = Color(0xFF181A26)
        val DepthContainerHighest = Color(0xFF202334)

        val PureBlackSurface = Color(0xFF000000)
        val PureBlackLow = Color(0xFF07070A)
        val PureBlackContainer = Color(0xFF0C0D12)
        val PureBlackHigh = Color(0xFF13141B)
        val PureBlackHighest = Color(0xFF1A1B24)

        val VoidBlack = Color(0xFF06070A)
        val NeonPurple = Color(0xFF9D6BFF)
        val NeonPink = Color(0xFFE86AD4)
        val DeepViolet = Color(0xFF7C3AED)
        val CrimsonNight = Color(0xFFFF3D6E)
        val CrimsonRose = Color(0xFFFF6B8B)
        val DeepCrimson = Color(0xFF9F1239)
        val ObsidianEmeraldBase = Color(0xFF050C09)
        val ObsidianEmerald = Color(0xFF1EE89A)
        val ObsidianEmeraldSecondary = Color(0xFF34D399)
        val DeepEmerald = Color(0xFF059669)
        val SolarAmberBase = Color(0xFF0C0804)
        val SolarAmber = Color(0xFFFFB84D)
        val SolarAmberSecondary = Color(0xFFF59E0B)
        val DeepAmber = Color(0xFFB45309)

        val GlassSpecularWhite = Color(0xFFE6E6E6)
        const val GlassBorderAlphaDark = 0.08f
        const val GlassBorderHighlightDark = 0.44f
        const val GlassRimTopLeftAlphaDark = 0.14f
        const val GlassRimBottomRightAlphaDark = 0.04f
        const val TrueBlackCardInnerGlowAlpha = 0.08f
        const val TrueBlackPillInnerGlowAlpha = 0.09f
    }

    object Radii {
        val ExtraSmall = 8.dp
        val Small = 12.dp
        val Medium = 16.dp
        val Card = 20.dp
        val Large = 24.dp
        val ExtraLarge = 32.dp
        val Pill = 999.dp
    }

    object Spacing {
        val Xs = 4.dp
        val Sm = 8.dp
        val Md = 12.dp
        val Lg = 16.dp
        val Xl = 20.dp
        val Xxl = 24.dp
    }

    object Blur {
        const val DefaultRadiusRaw = 48f
        val CardDp = 18.dp
        val PillDp = 24.dp
        val OverlayDp = 28.dp
        val BorderWidth = 1.dp
        val MatteBorderWidth = 0.9.dp
    }
}

/**
 * Curated one-tap visual presets that combine cleanly with any Surface style
 * (Matte, Glossy, or Liquid Glass) and switch live without an app restart.
 */
enum class HelioxThemePreset(
    val id: String,
    @param:StringRes val labelRes: Int,
    @param:StringRes val descriptionRes: Int,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val neutral: Color,
    val previewBase: Color,
    val previewAccentA: Color,
    val previewAccentB: Color,
    val usesDynamicAlbumAccent: Boolean,
    val usesPureBlack: Boolean,
    val depthBase: Color = HelioxDesignTokens.Colors.DepthBackground,
) {
    LIQUID_DARK_PURPLE(
        id = "heliox_liquid_dark_purple",
        labelRes = R.string.heliox_preset_liquid_dark_purple,
        descriptionRes = R.string.heliox_preset_liquid_dark_purple_desc,
        primary = HelioxDesignTokens.Colors.NeonPurple,
        secondary = HelioxDesignTokens.Colors.NeonPink,
        tertiary = HelioxDesignTokens.Colors.DeepViolet,
        neutral = HelioxDesignTokens.Colors.DepthContainer,
        previewBase = Color(0xFF120826),
        previewAccentA = HelioxDesignTokens.Colors.NeonPurple,
        previewAccentB = HelioxDesignTokens.Colors.NeonPink,
        usesDynamicAlbumAccent = false,
        usesPureBlack = false,
    ),
    CRIMSON_NIGHT(
        id = "heliox_crimson_night",
        labelRes = R.string.heliox_preset_crimson_night,
        descriptionRes = R.string.heliox_preset_crimson_night_desc,
        primary = HelioxDesignTokens.Colors.CrimsonNight,
        secondary = HelioxDesignTokens.Colors.CrimsonRose,
        tertiary = HelioxDesignTokens.Colors.DeepCrimson,
        neutral = Color(0xFF140B10),
        previewBase = Color(0xFF19060E),
        previewAccentA = HelioxDesignTokens.Colors.CrimsonNight,
        previewAccentB = HelioxDesignTokens.Colors.CrimsonRose,
        usesDynamicAlbumAccent = false,
        usesPureBlack = false,
    ),
    AMOLED_PURE(
        id = "heliox_amoled_pure",
        labelRes = R.string.heliox_preset_amoled_pure,
        descriptionRes = R.string.heliox_preset_amoled_pure_desc,
        primary = Color(0xFFA78BFA),
        secondary = Color(0xFFF472B6),
        tertiary = Color(0xFF6366F1),
        neutral = Color(0xFF0A0B10),
        previewBase = Color.Black,
        previewAccentA = Color(0xFFA78BFA),
        previewAccentB = Color(0xFFF472B6),
        usesDynamicAlbumAccent = false,
        usesPureBlack = true,
    ),
    DYNAMIC_ALBUM_ACCENT(
        id = "heliox_dynamic_album_accent",
        labelRes = R.string.heliox_preset_dynamic_album_accent,
        descriptionRes = R.string.heliox_preset_dynamic_album_accent_desc,
        primary = HelioxDesignTokens.Colors.NeonPurple,
        secondary = HelioxDesignTokens.Colors.NeonPink,
        tertiary = Color(0xFF38BDF8),
        neutral = HelioxDesignTokens.Colors.DepthContainer,
        previewBase = Color(0xFF12121A),
        previewAccentA = Color(0xFF8B5CF6),
        previewAccentB = Color(0xFFEC4899),
        usesDynamicAlbumAccent = true,
        usesPureBlack = false,
    ),
    OBSIDIAN_EMERALD(
        id = "heliox_obsidian_emerald",
        labelRes = R.string.heliox_preset_obsidian_emerald,
        descriptionRes = R.string.heliox_preset_obsidian_emerald_desc,
        primary = HelioxDesignTokens.Colors.ObsidianEmerald,
        secondary = HelioxDesignTokens.Colors.ObsidianEmeraldSecondary,
        tertiary = HelioxDesignTokens.Colors.DeepEmerald,
        neutral = Color(0xFF091510),
        previewBase = HelioxDesignTokens.Colors.ObsidianEmeraldBase,
        previewAccentA = HelioxDesignTokens.Colors.ObsidianEmerald,
        previewAccentB = HelioxDesignTokens.Colors.ObsidianEmeraldSecondary,
        usesDynamicAlbumAccent = false,
        usesPureBlack = false,
        depthBase = HelioxDesignTokens.Colors.ObsidianEmeraldBase,
    ),
    SOLAR_AMBER(
        id = "heliox_solar_amber",
        labelRes = R.string.heliox_preset_solar_amber,
        descriptionRes = R.string.heliox_preset_solar_amber_desc,
        primary = HelioxDesignTokens.Colors.SolarAmber,
        secondary = HelioxDesignTokens.Colors.SolarAmberSecondary,
        tertiary = HelioxDesignTokens.Colors.DeepAmber,
        neutral = Color(0xFF140E08),
        previewBase = HelioxDesignTokens.Colors.SolarAmberBase,
        previewAccentA = HelioxDesignTokens.Colors.SolarAmber,
        previewAccentB = HelioxDesignTokens.Colors.SolarAmberSecondary,
        usesDynamicAlbumAccent = false,
        usesPureBlack = false,
        depthBase = HelioxDesignTokens.Colors.SolarAmberBase,
    ),
}

@Immutable
data class HelioxThemeTokens(
    val activePreset: HelioxThemePreset? = null,
    val surfaceStyle: UiSurfaceStyle = UiSurfaceStyle.LIQUID_GLASS,
    val effectiveSurfaceStyle: UiSurfaceStyle = UiSurfaceStyle.LIQUID_GLASS,
    val pureBlack: Boolean = false,
    val darkTheme: Boolean = true,
    val disableBlur: Boolean = false,
    val blurRadiusDp: Dp = HelioxDesignTokens.Blur.PillDp,
    val depthBackground: Color = HelioxDesignTokens.Colors.DepthBackground,
    val cardSurface: Color = HelioxDesignTokens.Colors.DepthCard,
    val elevatedSurface: Color = HelioxDesignTokens.Colors.DepthElevated,
    val glassBorderColor: Color = Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassBorderAlphaDark),
    val accentPrimary: Color = HelioxDesignTokens.Colors.NeonPurple,
    val accentSecondary: Color = HelioxDesignTokens.Colors.NeonPink,
    val accentTertiary: Color = HelioxDesignTokens.Colors.DeepViolet,
    val radiusSmall: Dp = HelioxDesignTokens.Radii.Small,
    val radiusMedium: Dp = HelioxDesignTokens.Radii.Medium,
    val radiusCard: Dp = HelioxDesignTokens.Radii.Card,
    val radiusLarge: Dp = HelioxDesignTokens.Radii.Large,
    val spacingMd: Dp = HelioxDesignTokens.Spacing.Md,
    val spacingLg: Dp = HelioxDesignTokens.Spacing.Lg,
) {
    companion object {
        val Default = HelioxThemeTokens()
    }
}

val LocalHelioxTokens = staticCompositionLocalOf { HelioxThemeTokens.Default }

object HelioxTheme {
    val tokens: HelioxThemeTokens
        @Composable get() = LocalHelioxTokens.current
}

object HelioxThemePresets {
    val all: List<HelioxThemePreset> = HelioxThemePreset.entries

    fun findById(id: String): HelioxThemePreset? = HelioxThemePreset.entries.find { it.id == id }

    fun resolveActive(
        dynamicTheme: Boolean,
        pureBlack: Boolean,
        customThemeColorValue: String,
        useDarkTheme: Boolean,
    ): HelioxThemePreset? =
        when {
            dynamicTheme && !pureBlack -> HelioxThemePreset.DYNAMIC_ALBUM_ACCENT
            !dynamicTheme && useDarkTheme && pureBlack && customThemeColorValue == HelioxThemePreset.AMOLED_PURE.id ->
                HelioxThemePreset.AMOLED_PURE
            !dynamicTheme && useDarkTheme && !pureBlack ->
                HelioxThemePreset.entries.firstOrNull {
                    !it.usesDynamicAlbumAccent && !it.usesPureBlack && customThemeColorValue == it.id
                }
            else -> null
        }

    /**
     * Atomically applies a preset in DataStore while keeping the user's Surface style
     * (Matte, Glossy, or Liquid Glass) completely intact.
     */
    suspend fun applyPreset(
        context: Context,
        preset: HelioxThemePreset,
    ) {
        context.dataStore.edit { prefs ->
            if (preset.usesDynamicAlbumAccent) {
                prefs[DynamicThemeKey] = true
                prefs[PureBlackKey] = false
            } else {
                prefs[DynamicThemeKey] = false
                prefs[RandomThemeOnStartupKey] = false
                prefs[CustomThemeColorKey] = preset.id
                prefs[PureBlackKey] = preset.usesPureBlack
                prefs[DarkModeKey] = DarkMode.ON.name
            }
        }
    }
}

/**
 * Reusable 2x2 one-tap selector for [HelioxThemePreset] cards with live artwork orb preview.
 */
@Composable
fun HelioxThemePresetGrid(
    activePreset: HelioxThemePreset?,
    modifier: Modifier = Modifier,
    onPresetApplied: ((HelioxThemePreset) -> Unit)? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val coverPalette = LocalCoverGlassPalette.current
    val colorScheme = MaterialTheme.colorScheme
    val isDark = LocalPureBlack.current || LocalDarkTheme.current || colorScheme.surface.luminance() < 0.5f

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HelioxThemePresets.all.chunked(2).forEach { rowPresets ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowPresets.forEach { preset ->
                    val isSelected = activePreset == preset
                    HelioxThemePresetCard(
                        preset = preset,
                        selected = isSelected,
                        isDark = isDark,
                        coverPalette = coverPalette,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstantsCompat.CONTEXT_CLICK)
                            scope.launch {
                                HelioxThemePresets.applyPreset(context, preset)
                                onPresetApplied?.invoke(preset)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HelioxThemePresetCard(
    preset: HelioxThemePreset,
    selected: Boolean,
    isDark: Boolean,
    coverPalette: CoverGlassPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(HelioxDesignTokens.Radii.Card)
    val accentA =
        if (preset.usesDynamicAlbumAccent && coverPalette != CoverGlassPalette.Default) {
            coverPalette.vibrantAccent
        } else {
            preset.previewAccentA
        }
    val accentB =
        if (preset.usesDynamicAlbumAccent && coverPalette != CoverGlassPalette.Default) {
            coverPalette.ambientSecondary
        } else {
            preset.previewAccentB
        }
    val orbBrush =
        remember(preset.previewBase, accentA, accentB) {
            Brush.linearGradient(
                colors = listOf(preset.previewBase, accentA, accentB),
                start = Offset.Zero,
                end = Offset(120f, 120f),
            )
        }
    val activeAccent = accentA
    val borderColor =
        when {
            selected -> activeAccent.copy(alpha = 0.85f)
            isDark -> Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassBorderAlphaDark)
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        }
    val textPrimary =
        if (preset.usesPureBlack && isDark) Color.White else MaterialTheme.colorScheme.onSurface
    val textSecondary = textPrimary.copy(alpha = 0.68f)

    Box(
        modifier =
            modifier
                .clip(cardShape)
                .helioxLiquidGlass(
                    shape = cardShape,
                    role = UiSurfaceRole.CARD,
                    baseColor = if (preset.usesPureBlack) Color.Black else null,
                    accentColor = activeAccent,
                    pureBlack = preset.usesPureBlack,
                    showBorder = !selected,
                    hazeState = LocalBackdropHazeState.current,
                ).then(
                    if (selected) {
                        Modifier.border(width = 1.5.dp, color = borderColor, shape = cardShape)
                    } else {
                        Modifier
                    },
                ).semantics(mergeDescendants = true) {
                    this.selected = selected
                }.clickable(role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 12.dp),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(orbBrush)
                            .border(
                                width = 1.dp,
                                color = Color.White.copy(alpha = 0.28f),
                                shape = CircleShape,
                            ),
                )
                if (selected) {
                    Box(
                        modifier =
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(activeAccent.copy(alpha = 0.20f))
                                .border(
                                    width = 1.dp,
                                    color = activeAccent.copy(alpha = 0.72f),
                                    shape = CircleShape,
                                ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.check),
                            contentDescription = null,
                            tint = activeAccent,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(preset.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(preset.descriptionRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
