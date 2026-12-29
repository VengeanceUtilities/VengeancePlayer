package moe.rukamori.archivetune.ui.vengeance

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazePerformanceMode
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.constants.UiSurfaceStyle

enum class UiSurfaceRole {
    CARD,
    PILL,
    BOTTOM_BAR,
    DIALOG,
    SHEET,
    SETTINGS_TILE,
    PLAYER_OVERLAY,
}

val HelioxDepthBackground = HelioxDesignTokens.Colors.DepthBackground
val HelioxDepthCard = HelioxDesignTokens.Colors.DepthCard
val HelioxDepthElevated = HelioxDesignTokens.Colors.DepthElevated

val LocalUiSurfaceStyle = staticCompositionLocalOf { UiSurfaceStyle.LIQUID_GLASS }
val LocalBeatGlowEnabled = staticCompositionLocalOf { true }
val LocalPureBlack = staticCompositionLocalOf { false }
val LocalDarkTheme = staticCompositionLocalOf { true }
val LocalDisableBlur = staticCompositionLocalOf { false }
val LocalBlurRadius = staticCompositionLocalOf { HelioxDesignTokens.Blur.DefaultRadiusRaw }
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }
val LocalBackdropHazeState = staticCompositionLocalOf<HazeState?> { null }

/**
 * Resolves the effective surface rendering style so older Android versions (< API 31)
 * or disabled animations safely fall back from Live Liquid Glass to Matte without shader overhead.
 */
fun resolveEffectiveUiSurfaceStyle(
    requestedStyle: UiSurfaceStyle,
    disableAnimations: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): UiSurfaceStyle =
    if (requestedStyle == UiSurfaceStyle.LIQUID_GLASS &&
        (sdkInt < Build.VERSION_CODES.S || disableAnimations)
    ) {
        UiSurfaceStyle.MATTE
    } else {
        requestedStyle
    }

fun isUiSurfaceLiquidGlassFallbackActive(
    requestedStyle: UiSurfaceStyle,
    disableAnimations: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean =
    requestedStyle == UiSurfaceStyle.LIQUID_GLASS &&
        (sdkInt < Build.VERSION_CODES.S || disableAnimations)

fun isUiSurfaceLiquidGlassBlurDisabled(
    requestedStyle: UiSurfaceStyle,
    disableBlur: Boolean,
    disableAnimations: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean =
    requestedStyle == UiSurfaceStyle.LIQUID_GLASS &&
        disableBlur &&
        !isUiSurfaceLiquidGlassFallbackActive(requestedStyle, disableAnimations, sdkInt)

@Composable
fun rememberEffectiveUiSurfaceStyle(
    requestedStyle: UiSurfaceStyle = LocalUiSurfaceStyle.current,
): UiSurfaceStyle {
    val disableAnimations = LocalAnimationsDisabled.current
    return remember(requestedStyle, disableAnimations) {
        resolveEffectiveUiSurfaceStyle(
            requestedStyle = requestedStyle,
            disableAnimations = disableAnimations,
        )
    }
}

private fun Shape.toGlassRoundedShape(): RoundedCornerShape =
    when (this) {
        is RoundedCornerShape -> this
        RectangleShape -> RoundedCornerShape(0.dp)
        else -> RoundedCornerShape(HelioxDesignTokens.Radii.Large)
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun helioxSurfaceContainerColor(
    role: UiSurfaceRole = UiSurfaceRole.CARD,
    baseColor: Color? = null,
    accentColor: Color? = null,
    pureBlack: Boolean = LocalPureBlack.current,
    styleOverride: UiSurfaceStyle? = null,
): Color {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalCoverGlassPalette.current
    val tokens = LocalHelioxTokens.current
    val requestedStyle = styleOverride ?: LocalUiSurfaceStyle.current
    val disableAnimations = LocalAnimationsDisabled.current
    val effectiveStyle = resolveEffectiveUiSurfaceStyle(requestedStyle, disableAnimations)
    val isFallbackGradient = isUiSurfaceLiquidGlassFallbackActive(requestedStyle, disableAnimations)
    val isDark = pureBlack || LocalDarkTheme.current || colorScheme.surface.luminance() < colorScheme.onSurface.luminance()

    val resolvedBase =
        baseColor ?: when (role) {
            UiSurfaceRole.PILL -> if (pureBlack) Color.Black else HelioxDepthElevated
            UiSurfaceRole.BOTTOM_BAR -> if (pureBlack) Color.Black else HelioxDepthElevated
            UiSurfaceRole.CARD -> if (pureBlack) HelioxDesignTokens.Colors.PureBlackLow else HelioxDepthCard
            UiSurfaceRole.DIALOG -> if (pureBlack) HelioxDesignTokens.Colors.PureBlackHigh else if (isDark) HelioxDepthElevated else AlertDialogDefaults.containerColor
            UiSurfaceRole.SHEET -> if (pureBlack) HelioxDesignTokens.Colors.PureBlackLow else if (isDark) HelioxDepthCard else colorScheme.surfaceContainerLow
            UiSurfaceRole.SETTINGS_TILE -> if (pureBlack) HelioxDesignTokens.Colors.PureBlackLow else if (isDark) HelioxDepthCard else colorScheme.surfaceContainerLow
            UiSurfaceRole.PLAYER_OVERLAY -> colorScheme.surfaceContainerHigh
        }
    val usePresetAccent = tokens.activePreset != null && !tokens.activePreset.usesDynamicAlbumAccent
    val resolvedAccent =
        accentColor
            ?: if (!usePresetAccent && palette != CoverGlassPalette.Default) {
                palette.vibrantAccent
            } else {
                colorScheme.primary
            }

    return when (effectiveStyle) {
        UiSurfaceStyle.MATTE -> {
            val base =
                if (isFallbackGradient && palette != CoverGlassPalette.Default) {
                    lerp(resolvedBase.copy(alpha = 1f), palette.ambientDark, 0.25f)
                } else {
                    resolvedBase
                }
            if (role == UiSurfaceRole.PLAYER_OVERLAY) {
                base
            } else {
                base.copy(alpha = 1f)
            }
        }

        UiSurfaceStyle.GLOSSY -> {
            val mix =
                when (role) {
                    UiSurfaceRole.PILL, UiSurfaceRole.PLAYER_OVERLAY -> 0.24f
                    UiSurfaceRole.CARD, UiSurfaceRole.BOTTOM_BAR -> 0.18f
                    UiSurfaceRole.DIALOG, UiSurfaceRole.SHEET -> 0.15f
                    UiSurfaceRole.SETTINGS_TILE -> 0.13f
                }
            val mixed = lerp(resolvedBase.copy(alpha = 1f), resolvedAccent, mix)
            if (role == UiSurfaceRole.PLAYER_OVERLAY && resolvedBase.alpha < 0.99f) {
                mixed.copy(alpha = (resolvedBase.alpha + 0.08f).coerceAtMost(0.92f))
            } else {
                mixed
            }
        }

        UiSurfaceStyle.LIQUID_GLASS -> {
            val glassAlpha =
                when (role) {
                    UiSurfaceRole.PILL -> if (pureBlack) 0.56f else 0.44f
                    UiSurfaceRole.BOTTOM_BAR -> if (pureBlack) 0.58f else 0.46f
                    UiSurfaceRole.CARD, UiSurfaceRole.SETTINGS_TILE -> if (isDark) 0.48f else 0.62f
                    UiSurfaceRole.DIALOG, UiSurfaceRole.SHEET -> if (isDark) 0.78f else 0.86f
                    UiSurfaceRole.PLAYER_OVERLAY -> (resolvedBase.alpha.takeIf { it < 0.95f } ?: 0.22f).coerceIn(0.16f, 0.76f)
                }
            val tintTarget = if (isDark && !usePresetAccent && palette != CoverGlassPalette.Default) palette.ambientDark else resolvedAccent
            lerp(resolvedBase, tintTarget, if (isDark) 0.30f else 0.16f).copy(alpha = glassAlpha)
        }
    }
}

/**
 * Reusable global Heliox Liquid Glass refraction modifier extracted from the Floating Pill Nav Bar's
 * Haze shader pipeline. Adapts automatically to Surface style (Matte, Glossy, Liquid Glass),
 * Disable blur, Pure black, Disable animations, active theme tokens, and Android API level,
 * drawing a crisp 1dp directional hairline glass bevel.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalHazeApi::class)
fun Modifier.helioxLiquidGlass(
    shape: Shape,
    role: UiSurfaceRole = UiSurfaceRole.CARD,
    hazeState: HazeState? = null,
    baseColor: Color? = null,
    accentColor: Color? = null,
    pureBlack: Boolean = false,
    styleOverride: UiSurfaceStyle? = null,
    showBorder: Boolean = true,
    useBackdropRefraction: Boolean = true,
    expandLayerBounds: Boolean = true,
): Modifier =
    composed {
        val colorScheme = MaterialTheme.colorScheme
        val palette = LocalCoverGlassPalette.current
        val tokens = LocalHelioxTokens.current
        val disableAnimations = LocalAnimationsDisabled.current
        val disableBlur = LocalDisableBlur.current
        val configuredBlurRadius = LocalBlurRadius.current
        val effectivePureBlack = pureBlack || LocalPureBlack.current
        val requestedStyle = styleOverride ?: LocalUiSurfaceStyle.current
        val effectiveStyle = resolveEffectiveUiSurfaceStyle(requestedStyle, disableAnimations)
        val isFallbackGradient = isUiSurfaceLiquidGlassFallbackActive(requestedStyle, disableAnimations)
        val isDark =
            effectivePureBlack ||
                LocalDarkTheme.current ||
                colorScheme.surface.luminance() < colorScheme.onSurface.luminance()

        val resolvedBase =
            baseColor ?: when (role) {
                UiSurfaceRole.PILL -> if (effectivePureBlack) Color.Black else HelioxDepthElevated
                UiSurfaceRole.BOTTOM_BAR -> if (effectivePureBlack) Color.Black else HelioxDepthElevated
                UiSurfaceRole.CARD -> if (effectivePureBlack) HelioxDesignTokens.Colors.PureBlackLow else if (isDark) HelioxDepthCard else colorScheme.surfaceContainerLow
                UiSurfaceRole.DIALOG -> if (effectivePureBlack) HelioxDesignTokens.Colors.PureBlackHigh else if (isDark) HelioxDepthElevated else AlertDialogDefaults.containerColor
                UiSurfaceRole.SHEET -> if (effectivePureBlack) HelioxDesignTokens.Colors.PureBlackLow else if (isDark) HelioxDepthCard else colorScheme.surfaceContainerLow
                UiSurfaceRole.SETTINGS_TILE -> if (effectivePureBlack) HelioxDesignTokens.Colors.PureBlackLow else if (isDark) HelioxDepthCard else colorScheme.surfaceContainerLow
                UiSurfaceRole.PLAYER_OVERLAY -> colorScheme.surfaceContainerHigh
            }
        val usePresetAccent = tokens.activePreset != null && !tokens.activePreset.usesDynamicAlbumAccent
        val resolvedAccent =
            accentColor
                ?: if (!usePresetAccent && palette != CoverGlassPalette.Default) {
                    palette.vibrantAccent
                } else {
                    colorScheme.primary
                }

        val activeHazeState =
            if (useBackdropRefraction) {
                hazeState ?: LocalBackdropHazeState.current
            } else {
                null
            }

        val canUseHazeBackdrop =
            effectiveStyle == UiSurfaceStyle.LIQUID_GLASS &&
                !disableBlur &&
                activeHazeState != null &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        val opaqueBase = resolvedBase.copy(alpha = 1f)
        val backdropModifier =
            if (canUseHazeBackdrop && activeHazeState != null) {
                val hazeInput = remember(activeHazeState) { HazeInput.Sources(activeHazeState) }
                val tintAlpha =
                    when (role) {
                        UiSurfaceRole.PILL, UiSurfaceRole.BOTTOM_BAR -> if (isDark) 0.20f else 0.16f
                        UiSurfaceRole.CARD, UiSurfaceRole.SETTINGS_TILE -> if (isDark) 0.24f else 0.22f
                        UiSurfaceRole.SHEET -> if (isDark) 0.42f else 0.38f
                        UiSurfaceRole.DIALOG -> if (isDark) 0.46f else 0.42f
                        UiSurfaceRole.PLAYER_OVERLAY -> if (isDark) 0.16f else 0.12f
                    }
                val tintTarget =
                    if (effectivePureBlack) {
                        Color.Black
                    } else if (role == UiSurfaceRole.PLAYER_OVERLAY) {
                        lerp(opaqueBase, resolvedAccent, if (isDark) 0.34f else 0.18f)
                    } else if (isDark && !usePresetAccent && palette != CoverGlassPalette.Default) {
                        lerp(opaqueBase, palette.ambientDark, 0.35f)
                    } else {
                        lerp(opaqueBase, resolvedAccent, if (isDark) 0.18f else 0.10f)
                    }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val glassShape = remember(shape) { shape.toGlassRoundedShape() }
                    val glassStyle =
                        remember(glassShape, tintTarget, tintAlpha, isDark, role) {
                            GlassStyle.clear.then {
                                shape(glassShape)
                                backgroundColor(tintTarget)
                                tint(tintTarget.copy(alpha = tintAlpha))
                                whitePoint(if (isDark) -0.04f else 0.08f)
                                contrast(0f)
                                chromaMultiplier(if (role == UiSurfaceRole.PLAYER_OVERLAY) 1.12f else 1.06f)
                                specularIntensity(if (role == UiSurfaceRole.PLAYER_OVERLAY) 0.44f else 0.36f)
                                edgeShadow(Color.Black.copy(alpha = if (isDark) 0.12f else 0.06f))
                                ambientResponse(if (role == UiSurfaceRole.PLAYER_OVERLAY) 0.18f else 0.14f)
                                lightPosition(Alignment.TopStart)
                                chromaticAberrationStrength(0.14f)
                            }
                        }
                    Modifier
                        .clip(shape)
                        .hazeGlass(
                            input = hazeInput,
                            style = glassStyle,
                            performanceMode = HazePerformanceMode.Default,
                            expandLayerBounds = expandLayerBounds,
                        )
                } else {
                    val frostRadius = (configuredBlurRadius * 0.42f).coerceIn(14f, 28f).dp
                    val blurStyle =
                        remember(tintTarget, tintAlpha, frostRadius) {
                            HazeBlurStyle {
                                backgroundColor(tintTarget)
                                blurRadius(frostRadius)
                                noiseFactor(0.06f)
                                colorEffects(
                                    listOf(
                                        HazeColorEffect.tint(tintTarget.copy(alpha = (tintAlpha + 0.18f).coerceAtMost(0.75f))),
                                    ),
                                )
                                fallbackColorEffect(HazeColorEffect.tint(tintTarget))
                            }
                        }
                    Modifier
                        .clip(shape)
                        .hazeBlur(
                            input = hazeInput,
                            style = blurStyle,
                            expandLayerBounds = expandLayerBounds,
                        )
                }
            } else {
                Modifier
            }

        this
            .then(backdropModifier)
            .drawWithCache {
                val outline: Outline = shape.createOutline(size, layoutDirection, this)
                val clipPath = Path().apply { addOutline(outline) }
                val heightPx = size.height.coerceAtLeast(1f)
                val widthPx = size.width.coerceAtLeast(1f)
                val noiseBrush = VengeanceNoiseCache.noiseBrush
                val trueBlackInnerGlowAlpha =
                    if (role == UiSurfaceRole.PILL || role == UiSurfaceRole.BOTTOM_BAR) {
                        HelioxDesignTokens.Colors.TrueBlackPillInnerGlowAlpha
                    } else {
                        HelioxDesignTokens.Colors.TrueBlackCardInnerGlowAlpha
                    }
                val trueBlackInnerGlowBrush =
                    if (effectivePureBlack && isDark) {
                        Brush.radialGradient(
                            colors =
                                listOf(
                                    resolvedAccent.copy(alpha = trueBlackInnerGlowAlpha),
                                    Color.Transparent,
                                ),
                            center = Offset(widthPx * 0.16f, heightPx * 0.14f),
                            radius = maxOf(widthPx, heightPx) * 0.90f,
                        )
                    } else {
                        null
                    }
                val unifiedDarkRimBrush =
                    if (isDark) {
                        Brush.linearGradient(
                            colors =
                                listOf(
                                    Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimTopLeftAlphaDark),
                                    lerp(Color.White, resolvedAccent, 0.28f).copy(alpha = 0.08f),
                                    Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimBottomRightAlphaDark),
                                ),
                            start = Offset.Zero,
                            end = Offset(widthPx, heightPx),
                        )
                    } else {
                        null
                    }

                when (effectiveStyle) {
                    UiSurfaceStyle.MATTE -> {
                        val matteColor =
                            when {
                                effectivePureBlack && isDark -> {
                                    if (role == UiSurfaceRole.PLAYER_OVERLAY) resolvedBase else HelioxDesignTokens.Colors.PureBlackSurface
                                }
                                isFallbackGradient && palette != CoverGlassPalette.Default -> {
                                    lerp(resolvedBase, palette.ambientDark, 0.25f)
                                }
                                else -> resolvedBase
                            }.let { color ->
                                if (role == UiSurfaceRole.PLAYER_OVERLAY) color else color.copy(alpha = 1f)
                            }
                        val borderColor =
                            if (isDark) {
                                Color.White.copy(
                                    alpha =
                                        if (role == UiSurfaceRole.PLAYER_OVERLAY) {
                                            HelioxDesignTokens.Colors.GlassRimTopLeftAlphaDark
                                        } else {
                                            HelioxDesignTokens.Colors.GlassBorderAlphaDark
                                        },
                                )
                            } else {
                                colorScheme.outlineVariant.copy(alpha = 0.45f)
                            }
                        val strokeWidth =
                            if (effectivePureBlack && isDark) {
                                HelioxDesignTokens.Blur.BorderWidth.toPx()
                            } else {
                                HelioxDesignTokens.Blur.MatteBorderWidth.toPx()
                            }

                        onDrawBehind {
                            clipPath(clipPath) {
                                drawRect(color = matteColor)
                                if (trueBlackInnerGlowBrush != null) {
                                    drawRect(brush = trueBlackInnerGlowBrush)
                                } else if (isFallbackGradient && palette != CoverGlassPalette.Default) {
                                    drawRect(
                                        brush =
                                            Brush.linearGradient(
                                                colors =
                                                    listOf(
                                                        palette.ambientDark.copy(alpha = 0.22f),
                                                        palette.ambientSecondary.copy(alpha = 0.14f),
                                                    ),
                                                start = Offset.Zero,
                                                end = Offset(widthPx, heightPx),
                                            ),
                                    )
                                }
                                drawRect(brush = noiseBrush)
                            }
                            if (showBorder) {
                                if (unifiedDarkRimBrush != null && (effectivePureBlack || role == UiSurfaceRole.CARD || role == UiSurfaceRole.PILL || role == UiSurfaceRole.BOTTOM_BAR)) {
                                    drawPath(path = clipPath, brush = unifiedDarkRimBrush, style = Stroke(width = strokeWidth))
                                } else {
                                    drawPath(path = clipPath, color = borderColor, style = Stroke(width = strokeWidth))
                                }
                            }
                        }
                    }

                    UiSurfaceStyle.GLOSSY -> {
                        val mix =
                            when (role) {
                                UiSurfaceRole.PILL, UiSurfaceRole.PLAYER_OVERLAY -> 0.24f
                                UiSurfaceRole.CARD, UiSurfaceRole.BOTTOM_BAR -> 0.18f
                                UiSurfaceRole.DIALOG, UiSurfaceRole.SHEET -> 0.15f
                                UiSurfaceRole.SETTINGS_TILE -> 0.13f
                            }
                        val richBase =
                            if (effectivePureBlack && isDark) {
                                HelioxDesignTokens.Colors.PureBlackSurface
                            } else {
                                lerp(resolvedBase, resolvedAccent, mix)
                            }
                        val baseAlpha =
                            if (role == UiSurfaceRole.PLAYER_OVERLAY && resolvedBase.alpha < 0.99f) {
                                (resolvedBase.alpha + 0.10f).coerceIn(0.18f, 0.94f)
                            } else {
                                1f
                            }
                        val topColor =
                            if (effectivePureBlack && isDark) {
                                HelioxDesignTokens.Colors.PureBlackSurface.copy(alpha = baseAlpha)
                            } else {
                                lerp(richBase, Color.White, if (isDark) 0.10f else 0.16f).copy(alpha = baseAlpha)
                            }
                        val bottomColor =
                            if (effectivePureBlack && isDark) {
                                HelioxDesignTokens.Colors.PureBlackSurface.copy(alpha = baseAlpha)
                            } else {
                                lerp(richBase, Color.Black, if (isDark) 0.20f else 0.05f).copy(alpha = baseAlpha)
                            }
                        val fillBrush = Brush.verticalGradient(listOf(topColor, bottomColor), startY = 0f, endY = heightPx)
                        val sheenBrush =
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (effectivePureBlack && isDark) 0.07f else if (isDark) 0.20f else 0.40f),
                                0.42f to Color.White.copy(alpha = if (effectivePureBlack && isDark) 0.01f else if (isDark) 0.03f else 0.08f),
                                0.52f to Color.Transparent,
                                startY = 0f,
                                endY = heightPx,
                            )
                        val depthGlowBrush =
                            trueBlackInnerGlowBrush
                                ?: Brush.radialGradient(
                                    colors =
                                        listOf(
                                            resolvedAccent.copy(alpha = if (isDark) 0.22f else 0.14f),
                                            Color.Transparent,
                                        ),
                                    center = Offset(widthPx * 0.5f, heightPx * 0.92f),
                                    radius = maxOf(widthPx, heightPx) * 0.72f,
                                )
                        val rimBrush =
                            if (effectivePureBlack && isDark) {
                                Brush.linearGradient(
                                    colors =
                                        listOf(
                                            Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimTopLeftAlphaDark),
                                            resolvedAccent.copy(alpha = 0.16f),
                                            Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimBottomRightAlphaDark),
                                        ),
                                    start = Offset.Zero,
                                    end = Offset(widthPx, heightPx),
                                )
                            } else {
                                Brush.linearGradient(
                                    colors =
                                        listOf(
                                            Color.White.copy(alpha = if (isDark) HelioxDesignTokens.Colors.GlassRimTopLeftAlphaDark else 0.88f),
                                            resolvedAccent.copy(alpha = if (isDark) 0.18f else 0.34f),
                                            if (isDark) {
                                                Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimBottomRightAlphaDark)
                                            } else {
                                                Color.Black.copy(alpha = 0.14f)
                                            },
                                        ),
                                    start = Offset.Zero,
                                    end = Offset(widthPx, heightPx),
                                )
                            }
                        val strokeWidth = HelioxDesignTokens.Blur.BorderWidth.toPx()

                        onDrawBehind {
                            clipPath(clipPath) {
                                drawRect(brush = fillBrush)
                                drawRect(brush = sheenBrush)
                                drawRect(brush = depthGlowBrush)
                            }
                            if (showBorder) {
                                drawPath(path = clipPath, brush = rimBrush, style = Stroke(width = strokeWidth))
                            }
                        }
                    }

                    UiSurfaceStyle.LIQUID_GLASS -> {
                        val hasLiveOpticalBackdrop = canUseHazeBackdrop
                        val baseAlpha =
                            when {
                                hasLiveOpticalBackdrop && (role == UiSurfaceRole.PILL || role == UiSurfaceRole.BOTTOM_BAR) -> {
                                    if (isDark) 0.18f else 0.16f
                                }
                                hasLiveOpticalBackdrop && (role == UiSurfaceRole.CARD || role == UiSurfaceRole.SETTINGS_TILE) -> {
                                    if (isDark) 0.30f else 0.44f
                                }
                                hasLiveOpticalBackdrop && (role == UiSurfaceRole.DIALOG || role == UiSurfaceRole.SHEET) -> {
                                    if (isDark) 0.52f else 0.64f
                                }
                                hasLiveOpticalBackdrop -> {
                                    (resolvedBase.alpha.takeIf { it < 0.95f } ?: 0.20f).coerceIn(0.14f, 0.48f)
                                }
                                role == UiSurfaceRole.PILL || role == UiSurfaceRole.BOTTOM_BAR -> {
                                    if (effectivePureBlack) 0.86f else 0.56f
                                }
                                role == UiSurfaceRole.CARD || role == UiSurfaceRole.SETTINGS_TILE -> {
                                    if (effectivePureBlack) 0.88f else if (isDark) 0.62f else 0.76f
                                }
                                role == UiSurfaceRole.DIALOG || role == UiSurfaceRole.SHEET -> {
                                    if (effectivePureBlack) 0.92f else if (isDark) 0.84f else 0.90f
                                }
                                else -> {
                                    (resolvedBase.alpha.takeIf { it < 0.95f } ?: 0.24f).coerceIn(0.16f, 0.78f)
                                }
                            }
                        val tintTarget =
                            if (effectivePureBlack) {
                                HelioxDesignTokens.Colors.PureBlackSurface
                            } else if (role == UiSurfaceRole.PLAYER_OVERLAY) {
                                lerp(opaqueBase, resolvedAccent, if (isDark) 0.36f else 0.20f)
                            } else if (isDark && !usePresetAccent && palette != CoverGlassPalette.Default) {
                                palette.ambientDark
                            } else {
                                resolvedAccent
                            }
                        val frostedTint =
                            if (effectivePureBlack && isDark) {
                                HelioxDesignTokens.Colors.PureBlackSurface.copy(alpha = baseAlpha)
                            } else {
                                lerp(opaqueBase, tintTarget, if (isDark) 0.35f else 0.16f).copy(alpha = baseAlpha)
                            }
                        val specularColor =
                            if (role == UiSurfaceRole.PLAYER_OVERLAY) {
                                lerp(Color.White, resolvedAccent, 0.32f)
                            } else if (usePresetAccent || effectivePureBlack) {
                                lerp(Color.White, resolvedAccent, 0.18f)
                            } else {
                                palette.specularTint
                            }
                        val refractionWash =
                            if (effectivePureBlack && isDark) {
                                Brush.linearGradient(
                                    colors =
                                        listOf(
                                            Color.White.copy(alpha = 0.045f),
                                            Color.Transparent,
                                            Color.Transparent,
                                        ),
                                    start = Offset.Zero,
                                    end = Offset(widthPx * 0.65f, heightPx * 0.65f),
                                )
                            } else {
                                Brush.linearGradient(
                                    colors =
                                        listOf(
                                            Color.White.copy(alpha = if (isDark) 0.12f else 0.32f),
                                            specularColor.copy(alpha = if (isDark) 0.05f else 0.10f),
                                            Color.Black.copy(alpha = if (isDark) 0.06f else 0.02f),
                                        ),
                                    start = Offset.Zero,
                                    end = Offset(widthPx, heightPx),
                                )
                            }
                        val rimBrush =
                            Brush.linearGradient(
                                colors =
                                    listOf(
                                        lerp(
                                            Color.White,
                                            resolvedAccent,
                                            if (role == UiSurfaceRole.PLAYER_OVERLAY) 0.22f else 0f,
                                        ).copy(
                                            alpha =
                                                if (isDark) {
                                                    if (role == UiSurfaceRole.PLAYER_OVERLAY) {
                                                        0.28f
                                                    } else {
                                                        HelioxDesignTokens.Colors.GlassRimTopLeftAlphaDark
                                                    }
                                                } else {
                                                    0.80f
                                                },
                                        ),
                                        specularColor.copy(
                                            alpha =
                                                if (role == UiSurfaceRole.PLAYER_OVERLAY) {
                                                    0.20f
                                                } else if (isDark) {
                                                    0.10f
                                                } else {
                                                    0.28f
                                                },
                                        ),
                                        if (isDark) {
                                            Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimBottomRightAlphaDark)
                                        } else {
                                            Color.Black.copy(alpha = 0.16f)
                                        },
                                    ),
                                start = Offset.Zero,
                                end = Offset(widthPx, heightPx),
                            )
                        val strokeWidth = HelioxDesignTokens.Blur.BorderWidth.toPx()

                        onDrawBehind {
                            clipPath(clipPath) {
                                if (!hasLiveOpticalBackdrop) {
                                    drawRect(
                                        color =
                                            if (effectivePureBlack && isDark) {
                                                HelioxDesignTokens.Colors.PureBlackSurface
                                            } else {
                                                Color.White.copy(alpha = if (isDark) 0.04f else 0.12f)
                                            },
                                    )
                                }
                                drawRect(color = frostedTint)
                                drawRect(brush = refractionWash)
                                if (trueBlackInnerGlowBrush != null) {
                                    drawRect(brush = trueBlackInnerGlowBrush)
                                }
                                drawRect(brush = noiseBrush)
                            }
                            if (showBorder) {
                                drawPath(path = clipPath, brush = rimBrush, style = Stroke(width = strokeWidth))
                            }
                        }
                    }
                }
            }
    }

/**
 * Resolves theme- and artwork-adapted (baseColor, accentColor) glass tint pairs for
 * interactive overlays on the full-screen Player (bottom Queue/Lyrics/Sleep/Speaker bar,
 * top action circles, codec badge, and transport controls).
 */
@Composable
fun rememberPlayerGlassColors(
    foreground: Color,
    isHighlighted: Boolean = false,
    highlightColor: Color? = null,
): Pair<Color, Color> {
    val colorScheme = MaterialTheme.colorScheme
    val palette = LocalCoverGlassPalette.current
    val tokens = LocalHelioxTokens.current
    val usePresetAccent = tokens.activePreset != null && !tokens.activePreset.usesDynamicAlbumAccent
    val themeAccent =
        highlightColor
            ?: when {
                usePresetAccent -> tokens.accentPrimary
                palette != CoverGlassPalette.Default -> palette.vibrantAccent
                foreground != Color.White && foreground != Color.Black -> foreground
                else -> colorScheme.primary
            }
    val darkAnchor =
        when {
            tokens.pureBlack -> Color(0xFF0A0A10)
            !usePresetAccent && palette != CoverGlassPalette.Default -> palette.ambientDark
            else -> tokens.cardSurface
        }
    val mixFraction = if (isHighlighted) 0.36f else 0.18f
    val glassAlpha = if (isHighlighted) 0.36f else 0.20f
    val baseTint = lerp(darkAnchor, themeAccent, mixFraction).copy(alpha = glassAlpha)
    return remember(baseTint, themeAccent) { baseTint to themeAccent }
}

/**
 * Applies the active Heliox Player UI Surface Style (Matte, Glossy, or Liquid Glass)
 * behind the composable content via [helioxLiquidGlass].
 */
fun Modifier.helioxSurface(
    shape: Shape,
    role: UiSurfaceRole = UiSurfaceRole.CARD,
    baseColor: Color? = null,
    accentColor: Color? = null,
    pureBlack: Boolean = false,
    styleOverride: UiSurfaceStyle? = null,
    showBorder: Boolean = true,
    hazeState: HazeState? = null,
    useBackdropRefraction: Boolean = true,
): Modifier =
    helioxLiquidGlass(
        shape = shape,
        role = role,
        hazeState = hazeState,
        baseColor = baseColor,
        accentColor = accentColor,
        pureBlack = pureBlack,
        styleOverride = styleOverride,
        showBorder = showBorder,
        useBackdropRefraction = useBackdropRefraction,
    )

/**
 * Lightweight overlay decorator (micro-grain, sheen, 1dp directional glass rim) for Material
 * components that draw their own container or require edge highlights over content.
 */
fun Modifier.helioxSurfaceOverlay(
    shape: Shape,
    role: UiSurfaceRole = UiSurfaceRole.SETTINGS_TILE,
    accentColor: Color? = null,
    pureBlack: Boolean = false,
    styleOverride: UiSurfaceStyle? = null,
): Modifier =
    composed {
        val colorScheme = MaterialTheme.colorScheme
        val palette = LocalCoverGlassPalette.current
        val tokens = LocalHelioxTokens.current
        val disableAnimations = LocalAnimationsDisabled.current
        val effectivePureBlack = pureBlack || LocalPureBlack.current
        val requestedStyle = styleOverride ?: LocalUiSurfaceStyle.current
        val effectiveStyle = resolveEffectiveUiSurfaceStyle(requestedStyle, disableAnimations)
        val isDark =
            effectivePureBlack ||
                LocalDarkTheme.current ||
                colorScheme.surface.luminance() < colorScheme.onSurface.luminance()
        val usePresetAccent = tokens.activePreset != null && !tokens.activePreset.usesDynamicAlbumAccent
        val resolvedAccent =
            accentColor
                ?: if (!usePresetAccent && palette != CoverGlassPalette.Default) {
                    palette.vibrantAccent
                } else {
                    colorScheme.primary
                }

        drawWithCache {
            val outline: Outline = shape.createOutline(size, layoutDirection, this)
            val clipPath = Path().apply { addOutline(outline) }
            val heightPx = size.height.coerceAtLeast(1f)
            val widthPx = size.width.coerceAtLeast(1f)
            val noiseBrush = VengeanceNoiseCache.noiseBrush
            val trueBlackOverlayGlow =
                if (effectivePureBlack && isDark) {
                    Brush.radialGradient(
                        colors =
                            listOf(
                                resolvedAccent.copy(alpha = HelioxDesignTokens.Colors.TrueBlackCardInnerGlowAlpha),
                                Color.Transparent,
                            ),
                        center = Offset(widthPx * 0.16f, heightPx * 0.14f),
                        radius = maxOf(widthPx, heightPx) * 0.88f,
                    )
                } else {
                    null
                }

            when (effectiveStyle) {
                UiSurfaceStyle.MATTE -> {
                    val borderBrush =
                        if (isDark) {
                            Brush.linearGradient(
                                colors =
                                    listOf(
                                        Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimTopLeftAlphaDark),
                                        Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimBottomRightAlphaDark),
                                    ),
                                start = Offset.Zero,
                                end = Offset(widthPx, heightPx),
                            )
                        } else {
                            Brush.linearGradient(
                                colors =
                                    listOf(
                                        colorScheme.outlineVariant.copy(alpha = 0.45f),
                                        colorScheme.outlineVariant.copy(alpha = 0.45f),
                                    ),
                            )
                        }
                    val strokeWidth = HelioxDesignTokens.Blur.BorderWidth.toPx()
                    onDrawWithContent {
                        drawContent()
                        clipPath(clipPath) {
                            if (trueBlackOverlayGlow != null) {
                                drawRect(brush = trueBlackOverlayGlow)
                            }
                            drawRect(brush = noiseBrush)
                        }
                        drawPath(path = clipPath, brush = borderBrush, style = Stroke(width = strokeWidth))
                    }
                }

                UiSurfaceStyle.GLOSSY -> {
                    val topSheen =
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (effectivePureBlack && isDark) 0.06f else if (isDark) 0.12f else 0.28f),
                            0.38f to Color.Transparent,
                            startY = 0f,
                            endY = heightPx,
                        )
                    val rimBrush =
                        Brush.linearGradient(
                            colors =
                                listOf(
                                    Color.White.copy(alpha = if (isDark) HelioxDesignTokens.Colors.GlassRimTopLeftAlphaDark else 0.78f),
                                    resolvedAccent.copy(alpha = if (isDark) 0.18f else 0.30f),
                                    if (isDark) {
                                        Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimBottomRightAlphaDark)
                                    } else {
                                        Color.Black.copy(alpha = 0.12f)
                                    },
                                ),
                            start = Offset.Zero,
                            end = Offset(widthPx, heightPx),
                        )
                    val strokeWidth = HelioxDesignTokens.Blur.BorderWidth.toPx()
                    onDrawWithContent {
                        drawContent()
                        clipPath(clipPath) {
                            drawRect(brush = topSheen)
                            if (trueBlackOverlayGlow != null) {
                                drawRect(brush = trueBlackOverlayGlow)
                            }
                        }
                        drawPath(path = clipPath, brush = rimBrush, style = Stroke(width = strokeWidth))
                    }
                }

                UiSurfaceStyle.LIQUID_GLASS -> {
                    val specularColor =
                        if (usePresetAccent || effectivePureBlack) {
                            lerp(Color.White, resolvedAccent, 0.18f)
                        } else {
                            palette.specularTint
                        }
                    val glassWash =
                        Brush.linearGradient(
                            colors =
                                listOf(
                                    Color.White.copy(alpha = if (effectivePureBlack && isDark) 0.05f else if (isDark) 0.08f else 0.20f),
                                    Color.Transparent,
                                ),
                            start = Offset.Zero,
                            end = Offset(widthPx * 0.65f, heightPx * 0.65f),
                        )
                    val rimBrush =
                        Brush.linearGradient(
                            colors =
                                listOf(
                                    Color.White.copy(alpha = if (isDark) HelioxDesignTokens.Colors.GlassRimTopLeftAlphaDark else 0.72f),
                                    specularColor.copy(alpha = if (isDark) 0.10f else 0.26f),
                                    if (isDark) {
                                        Color.White.copy(alpha = HelioxDesignTokens.Colors.GlassRimBottomRightAlphaDark)
                                    } else {
                                        Color.Black.copy(alpha = 0.14f)
                                    },
                                ),
                            start = Offset.Zero,
                            end = Offset(widthPx, heightPx),
                        )
                    val strokeWidth = HelioxDesignTokens.Blur.BorderWidth.toPx()
                    onDrawWithContent {
                        drawContent()
                        clipPath(clipPath) {
                            drawRect(brush = glassWash)
                            if (trueBlackOverlayGlow != null) {
                                drawRect(brush = trueBlackOverlayGlow)
                            }
                            drawRect(brush = noiseBrush)
                        }
                        drawPath(path = clipPath, brush = rimBrush, style = Stroke(width = strokeWidth))
                    }
                }
            }
        }
    }
