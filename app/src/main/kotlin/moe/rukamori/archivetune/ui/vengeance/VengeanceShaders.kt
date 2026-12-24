package moe.rukamori.archivetune.ui.vengeance

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.LocalAnimationsDisabled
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
fun AmbientMeshBackground(
    modifier: Modifier = Modifier,
    palette: CoverGlassPalette = LocalCoverGlassPalette.current,
    baseColor: Color = VengeanceVoidBlack,
) {
    val disableAnimations = LocalAnimationsDisabled.current
    val effectiveStyle = rememberEffectiveUiSurfaceStyle()
    val timeState: State<Float> =
        if (disableAnimations || effectiveStyle == moe.rukamori.archivetune.constants.UiSurfaceStyle.MATTE) {
            remember { mutableFloatStateOf(0f) }
        } else {
            val infiniteTransition = rememberInfiniteTransition(label = "AmbientMeshTransition")
            infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 100f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 20_000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "AmbientMeshTime",
            )
        }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !disableAnimations &&
        effectiveStyle != moe.rukamori.archivetune.constants.UiSurfaceStyle.MATTE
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
                            shader.setFloatUniform("time", timeState.value)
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
                        onDrawBehind {
                            val t = timeState.value
                            val p1x = (0.3f + 0.2f * cos(t * 0.5f)) * size.width
                            val p1y = (0.3f + 0.2f * sin(t * 0.4f)) * size.height
                            val p2x = (0.7f + 0.2f * sin(t * 0.3f)) * size.width
                            val p2y = (0.7f + 0.2f * cos(t * 0.6f)) * size.height

                            drawRect(color = baseColor)
                            drawRect(
                                brush =
                                    Brush.radialGradient(
                                        colors = listOf(palette.ambientDark, Color.Transparent),
                                        center = Offset(p1x, p1y),
                                        radius = radius,
                                    ),
                            )
                            drawRect(
                                brush =
                                    Brush.radialGradient(
                                        colors = listOf(palette.ambientSecondary, Color.Transparent),
                                        center = Offset(p2x, p2y),
                                        radius = radius,
                                    ),
                            )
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
        val disableAnimations = LocalAnimationsDisabled.current
        val requestedStyle = LocalUiSurfaceStyle.current
        val effectiveStyle = resolveEffectiveUiSurfaceStyle(requestedStyle, disableAnimations)
        val isFallbackGradient = isUiSurfaceLiquidGlassFallbackActive(requestedStyle, disableAnimations)

        if (effectiveStyle != moe.rukamori.archivetune.constants.UiSurfaceStyle.LIQUID_GLASS) {
            return@composed Modifier.helioxSurface(
                shape = shape,
                role =
                    when (surfaceLevel) {
                        VengeanceGlassSurfaceLevel.FloatingPill -> UiSurfaceRole.PILL
                        VengeanceGlassSurfaceLevel.CardSurface -> UiSurfaceRole.CARD
                        VengeanceGlassSurfaceLevel.BaseCanvas -> UiSurfaceRole.BOTTOM_BAR
                    },
                baseColor =
                    if (isFallbackGradient) {
                        lerp(VengeanceVoidBlack, activePalette.ambientDark, 0.35f)
                    } else {
                        null
                    },
                accentColor = activePalette.vibrantAccent,
                showBorder = showSpecularBorder,
            )
        }

        drawWithCache {
            val outline: Outline = shape.createOutline(size, layoutDirection, this)
            val clipPath = Path().apply { addOutline(outline) }

            val baseWhite = Color.White.copy(alpha = surfaceLevel.baseWhiteAlpha)
            val glassTint =
                if (surfaceLevel == VengeanceGlassSurfaceLevel.BaseCanvas) {
                    baseWhite
                } else {
                    lerp(baseWhite, activePalette.ambientDark, 0.2f).copy(alpha = surfaceLevel.baseWhiteAlpha)
                }

            val specularRimBrush =
                Brush.verticalGradient(
                    colors =
                        listOf(
                            Color.White.copy(alpha = 0.32f),
                            activePalette.specularTint.copy(alpha = 0.16f),
                            Color.White.copy(alpha = 0.06f),
                        ),
                    startY = 0f,
                    endY = size.height.coerceAtLeast(1f),
                )
            val strokeWidthPx = 1.dp.toPx()
            val noiseBrush = VengeanceNoiseCache.noiseBrush

            onDrawBehind {
                clipPath(clipPath) {
                    drawRect(color = Color.White.copy(alpha = 0.06f))
                    drawRect(color = glassTint)
                    drawRect(brush = noiseBrush)
                }
                if (showSpecularBorder) {
                    drawPath(
                        path = clipPath,
                        brush = specularRimBrush,
                        style = Stroke(width = strokeWidthPx),
                    )
                }
            }
        }
    }
