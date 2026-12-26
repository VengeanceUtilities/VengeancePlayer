package moe.rukamori.archivetune.ui.vengeance

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.constants.UiSurfaceStyle
import moe.rukamori.archivetune.playback.VengeanceAudioBassAnalyzer
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val DisabledBassFlow = MutableStateFlow(0f)

@Immutable
data class CoverStageMotion(
    val gyroX: Float = 0f,
    val gyroY: Float = 0f,
    val bassLevel: Float = 0f,
    val activeStrength: Float = 0f,
    val accentColor: Color = Color.Unspecified,
    val secondaryColor: Color = Color.Unspecified,
)

val LocalCoverStageMotion = staticCompositionLocalOf<CoverStageMotion?> { null }

private const val BASS_AURA_AGSL = """
    uniform float2 resolution;
    uniform float2 auraCenter;
    uniform float time;
    uniform float bass;
    uniform float intensity;
    uniform float4 colorAccent;
    uniform float4 colorSecondary;

    half4 main(float2 fragCoord) {
        float minDim = max(min(resolution.x, resolution.y), 1.0);
        float2 uv = (fragCoord - auraCenter) / minDim;

        float lobeAngle = time;
        float2 offsetA = float2(cos(lobeAngle), sin(lobeAngle)) * (0.085 + bass * 0.045);
        float2 offsetB = float2(-sin(lobeAngle * 0.8), cos(lobeAngle * 0.8)) * (0.10 + bass * 0.04);

        float distA = length(uv - offsetA);
        float distB = length(uv - offsetB);

        float radius = 0.44 + bass * 0.16;
        float glowA = exp(-pow(distA / radius, 2.0) * 1.9);
        float glowB = exp(-pow(distB / (radius * 1.12), 2.0) * 1.85);

        float alphaA = glowA * (0.28 + bass * 0.28) * intensity;
        float alphaB = glowB * (0.22 + bass * 0.24) * intensity;

        float3 rgb = colorAccent.rgb * alphaA + colorSecondary.rgb * alphaB;
        float outAlpha = clamp(alphaA + alphaB * 0.82, 0.0, 0.78);
        return half4(half3(rgb), half(outAlpha));
    }
"""

/**
 * Modular portrait cover stage providing audio-reactive ambient Beat-Glow,
 * rolling auto-centered Gyro 3D tilt & specular reflection state, and zero-overhead
 * lifecycle/toggle pausing.
 */
@Composable
fun CoverStageWithBassAura(
    accentColor: Color,
    secondaryColor: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    beatGlowEnabled: Boolean = LocalBeatGlowEnabled.current,
    isStageActive: Boolean = true,
    enableGyroTilt: Boolean = true,
    enableInternalGestures: Boolean = false,
    auraCenterYFraction: Float = 0.56f,
    swipeProgress: Float = 0f,
    onDoubleTapBackward: () -> Unit = {},
    onDoubleTapForward: () -> Unit = {},
    onSwipeNext: () -> Unit = {},
    onSwipePrevious: () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current.density
    val disableAnimations = LocalAnimationsDisabled.current
    val disableBlur = LocalDisableBlur.current
    val effectiveStyle = rememberEffectiveUiSurfaceStyle()

    val bassActive = beatGlowEnabled && isStageActive

    val bassFlow =
        remember(bassActive) {
            if (bassActive) VengeanceAudioBassAnalyzer.bassLevel else DisabledBassFlow
        }
    val rawBass by bassFlow.collectAsStateWithLifecycle()

    val smoothedBass by animateFloatAsState(
        targetValue = if (bassActive) rawBass else 0f,
        animationSpec = tween(durationMillis = if (disableAnimations) 0 else 85),
        label = "coverAuraBass",
    )

    val auraStrength by animateFloatAsState(
        targetValue = if (bassActive) 1f else 0f,
        animationSpec = tween(durationMillis = if (disableAnimations) 0 else 360),
        label = "coverAuraStrength",
    )

    val auraPhase =
        if (bassActive && isPlaying && !disableAnimations) {
            val transition = rememberInfiniteTransition(label = "coverAuraPhase")
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 6.2831855f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 7200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart,
                    ),
                label = "coverAuraPhaseValue",
            ).value
        } else {
            0f
        }

    var targetGyroX by remember { mutableFloatStateOf(0f) }
    var targetGyroY by remember { mutableFloatStateOf(0f) }

    val gyroSensorEnabled = bassActive && enableGyroTilt && !disableAnimations
    DisposableEffect(context, gyroSensorEnabled) {
        if (!gyroSensorEnabled) {
            targetGyroX = 0f
            targetGyroY = 0f
            onDispose { }
        } else {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val rotationSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            val accelSensor =
                if (rotationSensor == null) {
                    sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                } else {
                    null
                }
            val activeSensor = rotationSensor ?: accelSensor
            if (sensorManager == null || activeSensor == null) {
                onDispose { }
            } else {
                var hasBaseline = false
                var baseX = 0f
                var baseY = 0f
                val rotationMatrix = FloatArray(9)
                val orientation = FloatArray(3)

                val listener =
                    object : SensorEventListener {
                        override fun onSensorChanged(event: SensorEvent) {
                            val rawX: Float
                            val rawY: Float
                            if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                                SensorManager.getOrientation(rotationMatrix, orientation)
                                rawX = orientation[1]
                                rawY = orientation[2]
                            } else {
                                rawX = event.values[1] * 0.1f
                                rawY = event.values[0] * 0.1f
                            }

                            if (!hasBaseline) {
                                baseX = rawX
                                baseY = rawY
                                hasBaseline = true
                            } else {
                                // Rolling baseline naturally re-centers around the user's holding posture.
                                baseX += (rawX - baseX) * 0.02f
                                baseY += (rawY - baseY) * 0.02f
                            }

                            val clampedX = ((rawX - baseX) * 14f).coerceIn(-5.5f, 5.5f)
                            val clampedY = ((rawY - baseY) * 14f).coerceIn(-5.5f, 5.5f)
                            targetGyroX += (clampedX - targetGyroX) * 0.16f
                            targetGyroY += (clampedY - targetGyroY) * 0.16f
                        }

                        override fun onAccuracyChanged(
                            sensor: Sensor?,
                            accuracy: Int,
                        ) = Unit
                    }

                sensorManager.registerListener(listener, activeSensor, SensorManager.SENSOR_DELAY_UI)
                onDispose {
                    sensorManager.unregisterListener(listener)
                }
            }
        }
    }

    val animatedGyroX by animateFloatAsState(
        targetValue = if (gyroSensorEnabled) targetGyroX else 0f,
        animationSpec = tween(durationMillis = if (disableAnimations) 0 else 110),
        label = "coverGyroX",
    )
    val animatedGyroY by animateFloatAsState(
        targetValue = if (gyroSensorEnabled) targetGyroY else 0f,
        animationSpec = tween(durationMillis = if (disableAnimations) 0 else 110),
        label = "coverGyroY",
    )

    val agslShader =
        remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { RuntimeShader(BASS_AURA_AGSL) }.getOrNull()
            } else {
                null
            }
        }

    val stageMotion =
        remember(animatedGyroX, animatedGyroY, smoothedBass, auraStrength, accentColor, secondaryColor) {
            CoverStageMotion(
                gyroX = animatedGyroX,
                gyroY = animatedGyroY,
                bassLevel = smoothedBass,
                activeStrength = auraStrength,
                accentColor = accentColor,
                secondaryColor = secondaryColor,
            )
        }

    var dragAccumulatedX by remember { mutableFloatStateOf(0f) }

    val gestureModifier =
        if (enableInternalGestures) {
            Modifier
                .pointerInput(onDoubleTapBackward, onDoubleTapForward) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            if (offset.x < size.width / 2f) {
                                onDoubleTapBackward()
                            } else {
                                onDoubleTapForward()
                            }
                        },
                    )
                }.pointerInput(onSwipeNext, onSwipePrevious) {
                    detectHorizontalDragGestures(
                        onDragStart = { dragAccumulatedX = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccumulatedX += dragAmount },
                        onDragEnd = {
                            if (dragAccumulatedX < -120f) {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onSwipeNext()
                            } else if (dragAccumulatedX > 120f) {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onSwipePrevious()
                            }
                            dragAccumulatedX = 0f
                        },
                        onDragCancel = { dragAccumulatedX = 0f },
                    )
                }
        } else {
            Modifier
        }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.then(gestureModifier),
    ) {
        if (auraStrength > 0.01f) {
            val useAgsl =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    agslShader != null &&
                    !disableAnimations &&
                    !disableBlur &&
                    effectiveStyle != UiSurfaceStyle.MATTE

            Canvas(modifier = Modifier.fillMaxSize()) {
                val centerX = size.width * 0.5f + animatedGyroY * 8f
                val centerY = size.height * auraCenterYFraction + animatedGyroX * 8f

                if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val shader = agslShader!!
                    shader.setFloatUniform("resolution", size.width, size.height)
                    shader.setFloatUniform("auraCenter", centerX, centerY)
                    shader.setFloatUniform("time", auraPhase)
                    shader.setFloatUniform("bass", smoothedBass)
                    shader.setFloatUniform("intensity", auraStrength)
                    shader.setFloatUniform(
                        "colorAccent",
                        accentColor.red,
                        accentColor.green,
                        accentColor.blue,
                        accentColor.alpha,
                    )
                    shader.setFloatUniform(
                        "colorSecondary",
                        secondaryColor.red,
                        secondaryColor.green,
                        secondaryColor.blue,
                        secondaryColor.alpha,
                    )
                    drawRect(brush = ShaderBrush(shader))
                } else {
                    val minDim = min(size.width, size.height)
                    val primaryRadius = (minDim * (0.48f + smoothedBass * 0.16f)).coerceAtLeast(1f)
                    val secondaryRadius = (minDim * (0.44f + smoothedBass * 0.14f)).coerceAtLeast(1f)
                    val primaryCenter =
                        Offset(
                            x = centerX + cos(auraPhase) * minDim * 0.05f,
                            y = centerY + sin(auraPhase) * minDim * 0.05f,
                        )
                    val secondaryCenter =
                        Offset(
                            x = centerX - sin(auraPhase * 0.8f) * minDim * 0.06f,
                            y = centerY + cos(auraPhase * 0.8f) * minDim * 0.06f,
                        )

                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        accentColor.copy(alpha = (0.28f + smoothedBass * 0.28f) * auraStrength),
                                        accentColor.copy(alpha = 0.08f * auraStrength),
                                        Color.Transparent,
                                    ),
                                center = primaryCenter,
                                radius = primaryRadius,
                            ),
                        radius = primaryRadius,
                        center = primaryCenter,
                    )
                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        secondaryColor.copy(alpha = (0.20f + smoothedBass * 0.22f) * auraStrength),
                                        Color.Transparent,
                                    ),
                                center = secondaryCenter,
                                radius = secondaryRadius,
                            ),
                        radius = secondaryRadius,
                        center = secondaryCenter,
                    )
                }
            }
        }

        val innerTransformModifier =
            if (enableInternalGestures && (auraStrength > 0.01f || dragAccumulatedX != 0f || swipeProgress != 0f)) {
                val baseScale = 1f + smoothedBass * 0.02f * auraStrength
                Modifier.graphicsLayer {
                    cameraDistance = 14f * density
                    translationX = swipeProgress * 40f + dragAccumulatedX * 0.2f
                    rotationX = animatedGyroX * auraStrength
                    rotationY = (animatedGyroY + (swipeProgress * 6f)) * auraStrength
                    scaleX = baseScale
                    scaleY = baseScale
                }
            } else {
                Modifier
            }

        CompositionLocalProvider(LocalCoverStageMotion provides stageMotion) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize().then(innerTransformModifier),
                content = content,
            )
        }
    }
}
