package moe.rukamori.archivetune.ui.vengeance

import android.os.Build
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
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

val LocalUiSurfaceStyle = staticCompositionLocalOf { UiSurfaceStyle.LIQUID_GLASS }
val LocalPureBlack = staticCompositionLocalOf { false }

/**
 * Resolves the effective surface rendering style so older Android versions (< API 33)
 * or disabled animations safely fall back from Live Liquid Glass to Matte without shader overhead.
 */
fun resolveEffectiveUiSurfaceStyle(
    requestedStyle: UiSurfaceStyle,
    disableAnimations: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): UiSurfaceStyle =
    if (requestedStyle == UiSurfaceStyle.LIQUID_GLASS &&
        (sdkInt < Build.VERSION_CODES.TIRAMISU || disableAnimations)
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
        (sdkInt < Build.VERSION_CODES.TIRAMISU || disableAnimations)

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
    val requestedStyle = styleOverride ?: LocalUiSurfaceStyle.current
    val disableAnimations = LocalAnimationsDisabled.current
    val effectiveStyle = resolveEffectiveUiSurfaceStyle(requestedStyle, disableAnimations)
    val isFallbackGradient = isUiSurfaceLiquidGlassFallbackActive(requestedStyle, disableAnimations)
    val isDark = pureBlack || colorScheme.surface.luminance() < colorScheme.onSurface.luminance()

    val resolvedBase =
        baseColor ?: when (role) {
            UiSurfaceRole.PILL -> if (pureBlack) Color.Black else colorScheme.surfaceContainerHigh
            UiSurfaceRole.BOTTOM_BAR -> if (pureBlack) Color.Black else colorScheme.surfaceContainer
            UiSurfaceRole.CARD -> if (pureBlack) Color(0xFF0A0B0E) else colorScheme.surfaceContainerLow
            UiSurfaceRole.DIALOG -> if (pureBlack) Color(0xFF0E1015) else AlertDialogDefaults.containerColor
            UiSurfaceRole.SHEET -> if (pureBlack) Color(0xFF0B0D11) else colorScheme.surfaceContainerLow
            UiSurfaceRole.SETTINGS_TILE -> if (pureBlack) Color(0xFF0B0C10) else colorScheme.surfaceContainerLow
            UiSurfaceRole.PLAYER_OVERLAY -> colorScheme.surfaceContainerHigh
        }
    val resolvedAccent =
        accentColor ?: if (palette != CoverGlassPalette.Default) palette.vibrantAccent else colorScheme.primary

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
                    UiSurfaceRole.PILL, UiSurfaceRole.PLAYER_OVERLAY -> 0.22f
                    UiSurfaceRole.CARD, UiSurfaceRole.BOTTOM_BAR -> 0.16f
                    UiSurfaceRole.DIALOG, UiSurfaceRole.SHEET -> 0.13f
                    UiSurfaceRole.SETTINGS_TILE -> 0.11f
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
                    UiSurfaceRole.PILL -> if (pureBlack) 0.72f else 0.76f
                    UiSurfaceRole.BOTTOM_BAR -> if (pureBlack) 0.68f else 0.72f
                    UiSurfaceRole.CARD, UiSurfaceRole.SETTINGS_TILE -> if (isDark) 0.68f else 0.78f
                    UiSurfaceRole.DIALOG, UiSurfaceRole.SHEET -> if (isDark) 0.86f else 0.90f
                    UiSurfaceRole.PLAYER_OVERLAY -> (resolvedBase.alpha.takeIf { it < 0.95f } ?: 0.22f).coerceIn(0.14f, 0.78f)
                }
            val tintTarget = if (isDark && palette != CoverGlassPalette.Default) palette.ambientDark else resolvedAccent
            lerp(resolvedBase, tintTarget, if (isDark) 0.34f else 0.14f).copy(alpha = glassAlpha)
        }
    }
}

/**
 * Applies the active Heliox Player UI Surface Style (Matte, Glossy, or Liquid Glass)
 * behind the composable content, with crisp border contrast, micro-grain, top sheen,
 * and automatic API/animation fallback.
 */
@OptIn(ExperimentalMaterial3Api::class)
fun Modifier.helioxSurface(
    shape: Shape,
    role: UiSurfaceRole = UiSurfaceRole.CARD,
    baseColor: Color? = null,
    accentColor: Color? = null,
    pureBlack: Boolean = false,
    styleOverride: UiSurfaceStyle? = null,
    showBorder: Boolean = true,
): Modifier =
    composed {
        val colorScheme = MaterialTheme.colorScheme
        val palette = LocalCoverGlassPalette.current
        val disableAnimations = LocalAnimationsDisabled.current
        val effectivePureBlack = pureBlack || LocalPureBlack.current
        val requestedStyle = styleOverride ?: LocalUiSurfaceStyle.current
        val effectiveStyle = resolveEffectiveUiSurfaceStyle(requestedStyle, disableAnimations)
        val isFallbackGradient = isUiSurfaceLiquidGlassFallbackActive(requestedStyle, disableAnimations)
        val isDark = effectivePureBlack || colorScheme.surface.luminance() < colorScheme.onSurface.luminance()

        val resolvedBase =
            baseColor ?: when (role) {
                UiSurfaceRole.PILL -> if (effectivePureBlack) Color.Black else colorScheme.surfaceContainerHigh
                UiSurfaceRole.BOTTOM_BAR -> if (effectivePureBlack) Color.Black else colorScheme.surfaceContainer
                UiSurfaceRole.CARD -> if (effectivePureBlack) Color(0xFF0A0B0E) else colorScheme.surfaceContainerLow
                UiSurfaceRole.DIALOG -> if (effectivePureBlack) Color(0xFF0E1015) else AlertDialogDefaults.containerColor
                UiSurfaceRole.SHEET -> if (effectivePureBlack) Color(0xFF0B0D11) else colorScheme.surfaceContainerLow
                UiSurfaceRole.SETTINGS_TILE -> if (effectivePureBlack) Color(0xFF0B0C10) else colorScheme.surfaceContainerLow
                UiSurfaceRole.PLAYER_OVERLAY -> colorScheme.surfaceContainerHigh
            }
        val resolvedAccent =
            accentColor ?: if (palette != CoverGlassPalette.Default) palette.vibrantAccent else colorScheme.primary

        drawWithCache {
            val outline: Outline = shape.createOutline(size, layoutDirection, this)
            val clipPath = Path().apply { addOutline(outline) }
            val heightPx = size.height.coerceAtLeast(1f)
            val widthPx = size.width.coerceAtLeast(1f)
            val noiseBrush = VengeanceNoiseCache.noiseBrush

            when (effectiveStyle) {
                UiSurfaceStyle.MATTE -> {
                    val matteColor =
                        if (isFallbackGradient && palette != CoverGlassPalette.Default) {
                            lerp(resolvedBase, palette.ambientDark, 0.25f)
                        } else {
                            resolvedBase
                        }.let { color ->
                            if (role == UiSurfaceRole.PLAYER_OVERLAY) color else color.copy(alpha = 1f)
                        }
                    val borderColor =
                        if (isDark) {
                            Color.White.copy(alpha = if (role == UiSurfaceRole.PLAYER_OVERLAY) 0.14f else 0.08f)
                        } else {
                            colorScheme.outlineVariant.copy(alpha = 0.45f)
                        }
                    val strokeWidth = 0.85.dp.toPx()

                    onDrawBehind {
                        clipPath(clipPath) {
                            drawRect(color = matteColor)
                            if (isFallbackGradient && palette != CoverGlassPalette.Default) {
                                drawRect(
                                    brush =
                                        Brush.linearGradient(
                                            colors = listOf(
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
                            drawPath(path = clipPath, color = borderColor, style = Stroke(width = strokeWidth))
                        }
                    }
                }

                UiSurfaceStyle.GLOSSY -> {
                    val mix =
                        when (role) {
                            UiSurfaceRole.PILL, UiSurfaceRole.PLAYER_OVERLAY -> 0.22f
                            UiSurfaceRole.CARD, UiSurfaceRole.BOTTOM_BAR -> 0.16f
                            UiSurfaceRole.DIALOG, UiSurfaceRole.SHEET -> 0.14f
                            UiSurfaceRole.SETTINGS_TILE -> 0.11f
                        }
                    val richBase = lerp(resolvedBase, resolvedAccent, mix)
                    val baseAlpha =
                        if (role == UiSurfaceRole.PLAYER_OVERLAY && resolvedBase.alpha < 0.99f) {
                            (resolvedBase.alpha + 0.10f).coerceIn(0.18f, 0.94f)
                        } else {
                            1f
                        }
                    val topColor = lerp(richBase, Color.White, if (isDark) 0.08f else 0.14f).copy(alpha = baseAlpha)
                    val bottomColor = lerp(richBase, Color.Black, if (isDark) 0.18f else 0.04f).copy(alpha = baseAlpha)
                    val fillBrush = Brush.verticalGradient(listOf(topColor, bottomColor), startY = 0f, endY = heightPx)
                    val sheenBrush =
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isDark) 0.16f else 0.36f),
                            0.45f to Color.White.copy(alpha = if (isDark) 0.02f else 0.06f),
                            0.52f to Color.Transparent,
                            startY = 0f,
                            endY = heightPx,
                        )
                    val depthGlowBrush =
                        Brush.radialGradient(
                            colors = listOf(
                                resolvedAccent.copy(alpha = if (isDark) 0.18f else 0.12f),
                                Color.Transparent,
                            ),
                            center = Offset(widthPx * 0.5f, heightPx * 0.92f),
                            radius = maxOf(widthPx, heightPx) * 0.72f,
                        )
                    val rimBrush =
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.50f else 0.85f),
                                resolvedAccent.copy(alpha = if (isDark) 0.32f else 0.38f),
                                Color.White.copy(alpha = if (isDark) 0.12f else 0.20f),
                            ),
                            startY = 0f,
                            endY = heightPx,
                        )
                    val strokeWidth = 1.25.dp.toPx()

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
                    val baseAlpha =
                        when (role) {
                            UiSurfaceRole.PILL -> 0.74f
                            UiSurfaceRole.BOTTOM_BAR -> 0.68f
                            UiSurfaceRole.CARD, UiSurfaceRole.SETTINGS_TILE -> if (isDark) 0.68f else 0.78f
                            UiSurfaceRole.DIALOG, UiSurfaceRole.SHEET -> if (isDark) 0.86f else 0.90f
                            UiSurfaceRole.PLAYER_OVERLAY -> (resolvedBase.alpha.takeIf { it < 0.95f } ?: 0.20f).coerceIn(0.14f, 0.76f)
                        }
                    val tintTarget = if (isDark && palette != CoverGlassPalette.Default) palette.ambientDark else resolvedAccent
                    val frostedTint = lerp(resolvedBase, tintTarget, if (isDark) 0.34f else 0.14f).copy(alpha = baseAlpha)
                    val refractionWash =
                        Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.10f else 0.28f),
                                palette.specularTint.copy(alpha = if (isDark) 0.04f else 0.10f),
                                Color.Transparent,
                            ),
                            start = Offset.Zero,
                            end = Offset(widthPx * 0.75f, heightPx),
                        )
                    val rimBrush =
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.38f else 0.74f),
                                palette.specularTint.copy(alpha = if (isDark) 0.22f else 0.36f),
                                Color.White.copy(alpha = 0.08f),
                            ),
                            startY = 0f,
                            endY = heightPx,
                        )
                    val strokeWidth = 1.dp.toPx()

                    onDrawBehind {
                        clipPath(clipPath) {
                            drawRect(color = Color.White.copy(alpha = if (isDark) 0.05f else 0.12f))
                            drawRect(color = frostedTint)
                            drawRect(brush = refractionWash)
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
 * Lightweight overlay decorator (micro-grain, sheen, refractive rim) for Material components
 * like SegmentedListItem or custom gradient cards that render their own base container fill.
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
        val disableAnimations = LocalAnimationsDisabled.current
        val effectivePureBlack = pureBlack || LocalPureBlack.current
        val requestedStyle = styleOverride ?: LocalUiSurfaceStyle.current
        val effectiveStyle = resolveEffectiveUiSurfaceStyle(requestedStyle, disableAnimations)
        val isDark = effectivePureBlack || colorScheme.surface.luminance() < colorScheme.onSurface.luminance()
        val resolvedAccent =
            accentColor ?: if (palette != CoverGlassPalette.Default) palette.vibrantAccent else colorScheme.primary

        drawWithCache {
            val outline: Outline = shape.createOutline(size, layoutDirection, this)
            val clipPath = Path().apply { addOutline(outline) }
            val heightPx = size.height.coerceAtLeast(1f)
            val noiseBrush = VengeanceNoiseCache.noiseBrush

            when (effectiveStyle) {
                UiSurfaceStyle.MATTE -> {
                    val borderColor =
                        if (isDark) Color.White.copy(alpha = 0.08f) else colorScheme.outlineVariant.copy(alpha = 0.42f)
                    val strokeWidth = 0.85.dp.toPx()
                    onDrawWithContent {
                        drawContent()
                        clipPath(clipPath) {
                            drawRect(brush = noiseBrush)
                        }
                        drawPath(path = clipPath, color = borderColor, style = Stroke(width = strokeWidth))
                    }
                }

                UiSurfaceStyle.GLOSSY -> {
                    val topSheen =
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isDark) 0.11f else 0.28f),
                            0.38f to Color.Transparent,
                            startY = 0f,
                            endY = heightPx,
                        )
                    val rimBrush =
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.40f else 0.72f),
                                resolvedAccent.copy(alpha = if (isDark) 0.26f else 0.30f),
                                Color.White.copy(alpha = 0.09f),
                            ),
                            startY = 0f,
                            endY = heightPx,
                        )
                    val strokeWidth = 1.15.dp.toPx()
                    onDrawWithContent {
                        drawContent()
                        clipPath(clipPath) {
                            drawRect(brush = topSheen)
                        }
                        drawPath(path = clipPath, brush = rimBrush, style = Stroke(width = strokeWidth))
                    }
                }

                UiSurfaceStyle.LIQUID_GLASS -> {
                    val glassWash =
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.07f else 0.18f),
                                Color.Transparent,
                            ),
                            startY = 0f,
                            endY = heightPx * 0.6f,
                        )
                    val rimBrush =
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.32f else 0.64f),
                                palette.specularTint.copy(alpha = if (isDark) 0.18f else 0.28f),
                                Color.White.copy(alpha = 0.07f),
                            ),
                            startY = 0f,
                            endY = heightPx,
                        )
                    val strokeWidth = 1.dp.toPx()
                    onDrawWithContent {
                        drawContent()
                        clipPath(clipPath) {
                            drawRect(brush = glassWash)
                            drawRect(brush = noiseBrush)
                        }
                        drawPath(path = clipPath, brush = rimBrush, style = Stroke(width = strokeWidth))
                    }
                }
            }
        }
    }
