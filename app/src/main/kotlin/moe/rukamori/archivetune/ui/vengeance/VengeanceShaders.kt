package moe.rukamori.archivetune.ui.vengeance

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.isActive
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.constants.UiSurfaceStyle
import java.util.Random
import kotlin.math.cos
import kotlin.math.sin

enum class VengeanceGlassSurfaceLevel(val baseWhiteAlpha: Float) {
    BaseCanvas(0.08f),
    CardSurface(0.12f),
    FloatingPill(0.14f),
}

/**
 * Generates and caches a small 64x64 tiled film-grain noise brush once instead of
 * allocating full-component bitmaps on every Liquid Glass draw cache invalidation.
 */
object VengeanceNoiseCache {
    private const val TILE_SIZE = 64

    val noiseBrush: ShaderBrush by lazy {
        val bitmap = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(TILE_SIZE * TILE_SIZE)
        val random = Random(42L)
        for (i in pixels.indices) {
            val luma = random.nextInt(256)
            pixels[i] = AndroidColor.argb(6, luma, luma, luma)
        }
        bitmap.setPixels(pixels, 0, TILE_SIZE, 0, 0, TILE_SIZE, TILE_SIZE)
        val shader = ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated)
        ShaderBrush(shader)
    }
}

private const val AMBIENT_MESH_AGSL = """
    uniform float2 resolution;
    uniform float time;
    uniform half4 color1;
    uniform half4 color2;
    uniform half4 colorBase;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / resolution;

        float2 p1 = float2(0.3 + 0.2 * cos(time * 0.5), 0.3 + 0.2 * sin(time * 0.4));
        float2 p2 = float2(0.7 + 0.2 * sin(time * 0.3), 0.7 + 0.2 * cos(time * 0.6));

        float d1 = distance(uv, p1);
        float d2 = distance(uv, p2);

        float w1 = smoothstep(0.8, 0.0, d1);
        float w2 = smoothstep(0.8, 0.0, d2);

        half4 mixedColor = mix(colorBase, color1, w1);
        mixedColor = mix(mixedColor, color2, w2);

        return mixedColor;
    }
"""

@Composable
fun HelioxRootDepthBackground(
    pureBlack: Boolean,
    useDarkTheme: Boolean,
    accentColor: Color,
    secondaryAccentColor: Color,
    modifier: Modifier = Modifier,
    isPlaying: Boolean? = null,
    isVisible: Boolean = true,
) {
    if (pureBlack) {
        Box(
            modifier =
                modifier
                    .fillMaxSize()
                    .background(Color.Black),
        )
        return
    }

    val palette = LocalCoverGlassPalette.current
    val tokens = LocalHelioxTokens.current
    val baseColor = if (useDarkTheme) tokens.depthBackground else MaterialTheme.colorScheme.background
    val preferPresetAccent = tokens.activePreset != null && !tokens.activePreset.usesDynamicAlbumAccent
    val effectivePrimary =
        when {
            preferPresetAccent -> lerp(baseColor, accentColor, 0.22f)
            palette != CoverGlassPalette.Default -> lerp(palette.ambientDark, accentColor, 0.24f)
            else -> lerp(baseColor, accentColor, if (useDarkTheme) 0.18f else 0.08f)
        }
    val effectiveSecondary =
        when {
            preferPresetAccent -> lerp(baseColor, secondaryAccentColor, 0.16f)
            palette != CoverGlassPalette.Default -> lerp(palette.ambientSecondary, secondaryAccentColor, 0.20f)
            else -> lerp(baseColor, secondaryAccentColor, if (useDarkTheme) 0.12f else 0.06f)
        }
    val resolvedPalette =
        remember(effectivePrimary, effectiveSecondary, palette, accentColor) {
            CoverGlassPalette(
                ambientDark = effectivePrimary,
                ambientSecondary = effectiveSecondary,
                vibrantAccent =
                    if (!preferPresetAccent && palette != CoverGlassPalette.Default) {
                        palette.vibrantAccent
                    } else {
                        accentColor
                    },
                specularTint = palette.specularTint,
            )
        }

    AmbientMeshBackground(
        modifier = modifier,
        palette = resolvedPalette,
        baseColor = baseColor,
        isPlaying = isPlaying,
        isVisible = isVisible,
    )
}

@Composable
fun AmbientMeshBackground(
    modifier: Modifier = Modifier,
    palette: CoverGlassPalette = LocalCoverGlassPalette.current,
    baseColor: Color = HelioxDepthBackground,
    isPlaying: Boolean? = null,
    isVisible: Boolean = true,
) {
    val disableAnimations = LocalAnimationsDisabled.current
    val effectiveStyle = rememberEffectiveUiSurfaceStyle()
    val lifecycleOwner = LocalLifecycleOwner.current
    val activeIsPlaying =
        isPlaying ?: (LocalPlayerConnection.current?.isPlaying?.collectAsStateWithLifecycle()?.value ?: false)
    val shouldAnimate =
        isVisible &&
            activeIsPlaying &&
            !disableAnimations &&
            effectiveStyle != UiSurfaceStyle.MATTE

    val timeState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(shouldAnimate, lifecycleOwner) {
        if (!shouldAnimate) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (isActive) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dtSeconds = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                        timeState.floatValue = (timeState.floatValue + dtSeconds * 3.0f) % 62.831855f
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !disableAnimations &&
        effectiveStyle != UiSurfaceStyle.MATTE
    ) {
        val shader = remember { RuntimeShader(AMBIENT_MESH_AGSL) }
        Canvas(
            modifier =
                modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val shaderBrush = ShaderBrush(shader)
                        onDrawBehind {
                            shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f))
                            shader.setFloatUniform("time", timeState.floatValue)
                            shader.setFloatUniform(
                                "color1",
                                palette.ambientDark.red,
                                palette.ambientDark.green,
                                palette.ambientDark.blue,
                                palette.ambientDark.alpha,
                            )
                            shader.setFloatUniform(
                                "color2",
                                palette.ambientSecondary.red,
                                palette.ambientSecondary.green,
                                palette.ambientSecondary.blue,
                                palette.ambientSecondary.alpha,
                            )
                            shader.setFloatUniform(
                                "colorBase",
                                baseColor.red,
                                baseColor.green,
                                baseColor.blue,
                                baseColor.alpha,
                            )
                            drawRect(brush = shaderBrush)
                        }
                    },
        ) { }
    } else {
        Canvas(
            modifier =
                modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val radius = (size.width * 0.8f).coerceAtLeast(1f)
                        val primaryBrush =
                            Brush.radialGradient(
                                colors = listOf(palette.ambientDark, Color.Transparent),
                                center = Offset.Zero,
                                radius = radius,
                            )
                        val secondaryBrush =
                            Brush.radialGradient(
                                colors = listOf(palette.ambientSecondary, Color.Transparent),
                                center = Offset.Zero,
                                radius = radius,
                            )
                        onDrawBehind {
                            val t = timeState.floatValue
                            val p1x = (0.3f + 0.2f * cos(t * 0.5f)) * size.width
                            val p1y = (0.3f + 0.2f * sin(t * 0.4f)) * size.height
                            val p2x = (0.7f + 0.2f * sin(t * 0.3f)) * size.width
                            val p2y = (0.7f + 0.2f * cos(t * 0.6f)) * size.height

                            drawRect(color = baseColor)
                            clipRect {
                                translate(left = p1x, top = p1y) {
                                    drawCircle(
                                        brush = primaryBrush,
                                        radius = radius,
                                        center = Offset.Zero,
                                    )
                                }
                                translate(left = p2x, top = p2y) {
                                    drawCircle(
                                        brush = secondaryBrush,
                                        radius = radius,
                                        center = Offset.Zero,
                                    )
                                }
                            }
                        }
                    },
        ) { }
    }
}

fun Modifier.vengeanceLiquidGlass(
    shape: Shape,
    surfaceLevel: VengeanceGlassSurfaceLevel = VengeanceGlassSurfaceLevel.FloatingPill,
    palette: CoverGlassPalette? = null,
    showSpecularBorder: Boolean = true,
): Modifier =
    composed {
        val activePalette = palette ?: LocalCoverGlassPalette.current
        val isFallbackGradient = isUiSurfaceLiquidGlassFallbackActive(LocalUiSurfaceStyle.current, LocalAnimationsDisabled.current)
        val role =
            when (surfaceLevel) {
                VengeanceGlassSurfaceLevel.FloatingPill -> UiSurfaceRole.PILL
                VengeanceGlassSurfaceLevel.CardSurface -> UiSurfaceRole.CARD
                VengeanceGlassSurfaceLevel.BaseCanvas -> UiSurfaceRole.BOTTOM_BAR
            }
        val activeHazeState =
            if (surfaceLevel == VengeanceGlassSurfaceLevel.FloatingPill || surfaceLevel == VengeanceGlassSurfaceLevel.BaseCanvas) {
                LocalHazeState.current ?: LocalBackdropHazeState.current
            } else {
                LocalBackdropHazeState.current
            }

        helioxLiquidGlass(
            shape = shape,
            role = role,
            hazeState = activeHazeState,
            baseColor =
                if (isFallbackGradient) {
                    lerp(HelioxDepthBackground, activePalette.ambientDark, 0.35f)
                } else {
                    null
                },
            accentColor = activePalette.vibrantAccent,
            showBorder = showSpecularBorder,
        )
    }
