package moe.rukamori.archivetune.ui.vengeance

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.constants.UiSurfaceStyle
import moe.rukamori.archivetune.playback.VengeanceAudioBassAnalyzer
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private val DisabledBassFlow = MutableStateFlow(0f)

@Stable
class CoverStageMotion(
    private val gyroXState: State<Float>,
    private val gyroYState: State<Float>,
    private val bassLevelState: State<Float>,
    private val activeStrengthState: State<Float>,
    val accentColor: Color = Color.Unspecified,
    val secondaryColor: Color = Color.Unspecified,
) {
    val gyroX: Float get() = gyroXState.value
    val gyroY: Float get() = gyroYState.value
    val bassLevel: Float get() = bassLevelState.value
    val activeStrength: Float get() = activeStrengthState.value
}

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
 * draw/layer-phase updates without frame-rate recompositions.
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val disableAnimations = LocalAnimationsDisabled.current
    val disableBlur = LocalDisableBlur.current
    val effectiveStyle = rememberEffectiveUiSurfaceStyle()

    val bassActive = beatGlowEnabled && isStageActive

    val bassFlow =
        remember(bassActive) {
            if (bassActive) VengeanceAudioBassAnalyzer.bassLevel else DisabledBassFlow
        }
    val smoothedBassAnim = remember { Animatable(0f) }
    LaunchedEffect(bassActive, bassFlow, disableAnimations, lifecycleOwner) {
        if (!bassActive) {
            if (disableAnimations) smoothedBassAnim.snapTo(0f) else smoothedBassAnim.animateTo(0f, tween(85))
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            bassFlow.collectLatest { level ->
                if (disableAnimations) {
                    smoothedBassAnim.snapTo(level)
                } else {
                    smoothedBassAnim.animateTo(level, tween(85))
                }
            }
        }
    }
    val smoothedBassState = smoothedBassAnim.asState()

    val auraStrengthState =
        animateFloatAsState(
            targetValue = if (bassActive) 1f else 0f,
            animationSpec = tween(durationMillis = if (disableAnimations) 0 else 360),
            label = "coverAuraStrength",
        )

    val auraPhaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(bassActive, isPlaying, disableAnimations, lifecycleOwner) {
        if (!bassActive || !isPlaying || disableAnimations) return@LaunchedEffect
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var lastNanos = 0L
            while (isActive) {
                withFrameNanos { frameNanos ->
                    if (lastNanos != 0L) {
                        val dtSeconds = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                        auraPhaseState.floatValue = (auraPhaseState.floatValue + dtSeconds * 0.87266463f) % 31.415927f
                    }
                    lastNanos = frameNanos
                }
            }
        }
    }

    val targetGyroFlow = remember { MutableStateFlow(0L) }
    val gyroXAnim = remember { Animatable(0f) }
    val gyroYAnim = remember { Animatable(0f) }

    val gyroSensorEnabled = bassActive && enableGyroTilt && !disableAnimations
    DisposableEffect(context, gyroSensorEnabled) {
        if (!gyroSensorEnabled) {
            targetGyroFlow.value = 0L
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
                var filteredX = 0f
                var filteredY = 0f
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
                            filteredX += (clampedX - filteredX) * 0.16f
                            filteredY += (clampedY - filteredY) * 0.16f
                            targetGyroFlow.value =
                                (filteredX.toRawBits().toLong() shl 32) or (filteredY.toRawBits().toLong() and 0xffffffffL)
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

    LaunchedEffect(gyroSensorEnabled, disableAnimations, lifecycleOwner) {
        if (!gyroSensorEnabled) {
            if (disableAnimations) {
                gyroXAnim.snapTo(0f)
                gyroYAnim.snapTo(0f)
            } else {
                gyroXAnim.animateTo(0f, tween(110))
                gyroYAnim.animateTo(0f, tween(110))
            }
            return@LaunchedEffect
        }
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            targetGyroFlow.collectLatest { packed ->
                val targetX = Float.fromBits((packed ushr 32).toInt())
                val targetY = Float.fromBits(packed.toInt())
                gyroXAnim.snapTo(gyroXAnim.value + (targetX - gyroXAnim.value) * 0.45f)
                gyroYAnim.snapTo(gyroYAnim.value + (targetY - gyroYAnim.value) * 0.45f)
            }
        }
    }
    val animatedGyroXState = gyroXAnim.asState()
    val animatedGyroYState = gyroYAnim.asState()

    val agslShader =
        remember {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { RuntimeShader(BASS_AURA_AGSL) }.getOrNull()
            } else {
                null
            }
        }

    val stageMotion =
        remember(
            accentColor,
            secondaryColor,
            animatedGyroXState,
            animatedGyroYState,
            smoothedBassState,
            auraStrengthState,
        ) {
            CoverStageMotion(
                gyroXState = animatedGyroXState,
                gyroYState = animatedGyroYState,
                bassLevelState = smoothedBassState,
                activeStrengthState = auraStrengthState,
                accentColor = accentColor,
                secondaryColor = secondaryColor,
            )
        }

    val dragAccumulatedXState = remember { mutableFloatStateOf(0f) }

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
                        onDragStart = { dragAccumulatedXState.floatValue = 0f },
                        onHorizontalDrag = { _, dragAmount -> dragAccumulatedXState.floatValue += dragAmount },
                        onDragEnd = {
                            val dragX = dragAccumulatedXState.floatValue
                            if (dragX < -120f) {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onSwipeNext()
                            } else if (dragX > 120f) {
                                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onSwipePrevious()
                            }
                            dragAccumulatedXState.floatValue = 0f
                        },
                        onDragCancel = { dragAccumulatedXState.floatValue = 0f },
                    )
                }
        } else {
            Modifier
        }

    val useAgsl =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            agslShader != null &&
            !disableAnimations &&
            !disableBlur &&
            effectiveStyle != UiSurfaceStyle.MATTE

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.then(gestureModifier),
    ) {
        Canvas(
            modifier =
                Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val minDim = min(size.width, size.height)
                        val maxPrimaryRadius = (minDim * 0.64f).coerceAtLeast(1f)
                        val maxSecondaryRadius = (minDim * 0.58f).coerceAtLeast(1f)
                        val agslBrush =
                            if (useAgsl && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                ShaderBrush(agslShader!!)
                            } else {
                                null
                            }
                        val fallbackPrimaryBrush =
                            if (agslBrush == null) {
                                Brush.radialGradient(
                                    colors =
                                        listOf(
                                            accentColor,
                                            accentColor.copy(alpha = 0.28f),
                                            Color.Transparent,
                                        ),
                                    center = Offset.Zero,
                                    radius = maxPrimaryRadius,
                                )
                            } else {
                                null
                            }
                        val fallbackSecondaryBrush =
                            if (agslBrush == null) {
                                Brush.radialGradient(
                                    colors =
                                        listOf(
                                            secondaryColor,
                                            Color.Transparent,
                                        ),
                                    center = Offset.Zero,
                                    radius = maxSecondaryRadius,
                                )
                            } else {
                                null
                            }

                        onDrawBehind {
                            val strength = auraStrengthState.value
                            if (strength <= 0.01f) return@onDrawBehind

                            val bass = smoothedBassState.value
                            val phase = auraPhaseState.floatValue
                            val gyroX = animatedGyroXState.value
                            val gyroY = animatedGyroYState.value
                            val centerX = size.width * 0.5f + gyroY * 8f
                            val centerY = size.height * auraCenterYFraction + gyroX * 8f

                            if (agslBrush != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val shader = agslShader!!
                                shader.setFloatUniform("resolution", size.width, size.height)
                                shader.setFloatUniform("auraCenter", centerX, centerY)
                                shader.setFloatUniform("time", phase)
                                shader.setFloatUniform("bass", bass)
                                shader.setFloatUniform("intensity", strength)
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
                                drawRect(brush = agslBrush)
                            } else if (fallbackPrimaryBrush != null && fallbackSecondaryBrush != null) {
                                val primaryCenterX = centerX + cos(phase) * minDim * 0.05f
                                val primaryCenterY = centerY + sin(phase) * minDim * 0.05f
                                val secondaryCenterX = centerX - sin(phase * 0.8f) * minDim * 0.06f
                                val secondaryCenterY = centerY + cos(phase * 0.8f) * minDim * 0.06f

                                val primaryScale = (0.48f + bass * 0.16f) / 0.64f
                                val secondaryScale = (0.44f + bass * 0.14f) / 0.58f
                                val primaryAlpha = ((0.28f + bass * 0.28f) * strength).coerceIn(0f, 1f)
                                val secondaryAlpha = ((0.20f + bass * 0.22f) * strength).coerceIn(0f, 1f)

                                clipRect {
                                    withTransform({
                                        translate(left = primaryCenterX, top = primaryCenterY)
                                        scale(scaleX = primaryScale, scaleY = primaryScale, pivot = Offset.Zero)
                                    }) {
                                        drawCircle(
                                            brush = fallbackPrimaryBrush,
                                            radius = maxPrimaryRadius,
                                            center = Offset.Zero,
                                            alpha = primaryAlpha,
                                        )
                                    }
                                    withTransform({
                                        translate(left = secondaryCenterX, top = secondaryCenterY)
                                        scale(scaleX = secondaryScale, scaleY = secondaryScale, pivot = Offset.Zero)
                                    }) {
                                        drawCircle(
                                            brush = fallbackSecondaryBrush,
                                            radius = maxSecondaryRadius,
                                            center = Offset.Zero,
                                            alpha = secondaryAlpha,
                                        )
                                    }
                                }
                            }
                        }
                    },
        ) { }

        val innerTransformModifier =
            if (enableInternalGestures) {
                Modifier.graphicsLayer {
                    val strength = auraStrengthState.value
                    val dragX = dragAccumulatedXState.floatValue
                    if (strength > 0.01f || dragX != 0f || swipeProgress != 0f) {
                        val bass = smoothedBassState.value
                        val baseScale = 1f + bass * 0.02f * strength
                        cameraDistance = 14f * density
                        translationX = swipeProgress * 40f + dragX * 0.2f
                        rotationX = animatedGyroXState.value * strength
                        rotationY = (animatedGyroYState.value + (swipeProgress * 6f)) * strength
                        scaleX = baseScale
                        scaleY = baseScale
                    } else {
                        translationX = 0f
                        rotationX = 0f
                        rotationY = 0f
                        scaleX = 1f
                        scaleY = 1f
                    }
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
