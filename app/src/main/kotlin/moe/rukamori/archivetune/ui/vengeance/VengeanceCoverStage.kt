package moe.rukamori.archivetune.ui.vengeance

import android.content.Context
import android.graphics.RuntimeShader
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.constants.UiSurfaceStyle
import moe.rukamori.archivetune.playback.VengeanceAudioBassAnalyzer

private const val BASS_AURA_AGSL = """
    uniform float2 resolution;
    uniform float bassLevel;
    uniform half4 color1;
    uniform half4 color2;

    half4 main(float2 fragCoord) {
        float2 uv = fragCoord / resolution;
        float2 center = float2(0.5, 0.5);
        float d = distance(uv, center);

        float radius = 0.45 + (bassLevel * 0.15);
        float glow = 1.0 - smoothstep(radius - 0.1, radius + 0.3 + (bassLevel * 0.2), d);

        float angle = atan((uv.y - center.y) / (uv.x - center.x));
        float distortion = sin(angle * 8.0) * 0.02 * bassLevel;
        glow += distortion * (1.0 - d);

        half4 mixedColor = mix(color1, color2, d);
        return mixedColor * glow * (0.6 + bassLevel * 0.4);
    }
"""

@Composable
fun CoverStageWithBassAura(
    isPlaying: Boolean,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekBackward10s: () -> Unit,
    onSeekForward10s: () -> Unit,
    modifier: Modifier = Modifier,
    palette: CoverGlassPalette = LocalCoverGlassPalette.current,
    content: @Composable BoxScope.() -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val disableAnimations = LocalAnimationsDisabled.current
    val scope = rememberCoroutineScope()

    val bassLevelState = VengeanceAudioBassAnalyzer.bassLevel.collectAsStateWithLifecycle()

    val reboundOffsetX = remember { Animatable(0f) }
    var activeDragX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val dragThresholdPx = with(density) { 80.dp.toPx() }

    var showBackwardSeekFeedback by remember { mutableStateOf(false) }
    var showForwardSeekFeedback by remember { mutableStateOf(false) }
    var seekFeedbackTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(showBackwardSeekFeedback, showForwardSeekFeedback, seekFeedbackTick) {
        if (showBackwardSeekFeedback || showForwardSeekFeedback) {
            delay(500)
            showBackwardSeekFeedback = false
            showForwardSeekFeedback = false
        }
    }

    var rawGyroX by remember { mutableFloatStateOf(0f) }
    var rawGyroY by remember { mutableFloatStateOf(0f) }

    DisposableEffect(context, disableAnimations) {
        if (disableAnimations) {
            rawGyroX = 0f
            rawGyroY = 0f
            return@DisposableEffect onDispose { }
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor =
            sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
                ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        val listener =
            object : SensorEventListener {
                private var filteredX = 0f
                private var filteredY = 0f

                override fun onSensorChanged(event: SensorEvent?) {
                    if (event == null) return
                    when (event.sensor.type) {
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            val targetX = event.values[1] * 20f
                            val targetY = event.values[0] * 20f
                            filteredX = filteredX * 0.8f + targetX * 0.2f
                            filteredY = filteredY * 0.8f + targetY * 0.2f
                        }
                        Sensor.TYPE_ACCELEROMETER -> {
                            val targetX = -event.values[1] * 2f
                            val targetY = event.values[0] * 2f
                            filteredX = filteredX * 0.8f + targetX * 0.2f
                            filteredY = filteredY * 0.8f + targetY * 0.2f
                        }
                    }
                    rawGyroX = filteredX.coerceIn(-6f, 6f)
                    rawGyroY = filteredY.coerceIn(-6f, 6f)
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

        if (sensor != null && sensorManager != null) {
            sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sensorManager?.unregisterListener(listener)
        }
    }

    val gyroX by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (disableAnimations) 0f else rawGyroX,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 200f),
        label = "GyroX",
    )
    val gyroY by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (disableAnimations) 0f else rawGyroY,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = 200f),
        label = "GyroY",
    )

    val effectiveStyle = rememberEffectiveUiSurfaceStyle()
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !disableAnimations &&
            effectiveStyle == UiSurfaceStyle.LIQUID_GLASS
        ) {
            val auraShader = remember { RuntimeShader(BASS_AURA_AGSL) }
            Canvas(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (isPlaying) 1f else 0.35f
                        }.drawWithCache {
                            val brush = ShaderBrush(auraShader)
                            onDrawBehind {
                                val bass = bassLevelState.value
                                val c1 = palette.vibrantAccent.copy(alpha = 0.5f)
                                val c2 = palette.ambientSecondary.copy(alpha = 0.3f)
                                auraShader.setFloatUniform(
                                    "resolution",
                                    size.width.coerceAtLeast(1f),
                                    size.height.coerceAtLeast(1f),
                                )
                                auraShader.setFloatUniform("bassLevel", bass)
                                auraShader.setFloatUniform("color1", c1.red, c1.green, c1.blue, c1.alpha)
                                auraShader.setFloatUniform("color2", c2.red, c2.green, c2.blue, c2.alpha)
                                drawRect(brush = brush)
                            }
                        },
            ) { }
        } else {
            Canvas(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val bass = if (disableAnimations) 0f else bassLevelState.value
                            val pulseScale = 1f + bass * 0.15f
                            scaleX = pulseScale
                            scaleY = pulseScale
                            alpha = if (isPlaying) (0.3f + bass * 0.3f) else 0f
                        }.drawWithCache {
                            val radius = (size.width * 0.65f).coerceAtLeast(1f)
                            val radialBrush =
                                Brush.radialGradient(
                                    colors = listOf(palette.vibrantAccent, palette.ambientSecondary, Color.Transparent),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = radius,
                                )
                            onDrawBehind {
                                drawRect(brush = radialBrush)
                            }
                        },
            ) { }
        }

        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val tx = if (isDragging) activeDragX else reboundOffsetX.value
                        translationX = tx
                        rotationX = gyroX
                        rotationY = gyroY + (tx / dragThresholdPx) * 10f
                        cameraDistance = 12f * density.density
                        val scale = 1.06f + if (!isPlaying || disableAnimations) 0f else bassLevelState.value * 0.03f
                        scaleX = scale
                        scaleY = scale
                    }.pointerInput(onSeekBackward10s, onSeekForward10s) {
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                seekFeedbackTick++
                                if (tapOffset.x < size.width / 2f) {
                                    onSeekBackward10s()
                                    showBackwardSeekFeedback = true
                                } else {
                                    onSeekForward10s()
                                    showForwardSeekFeedback = true
                                }
                            },
                        )
                    }.pointerInput(onSkipNext, onSkipPrevious, dragThresholdPx) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                activeDragX = reboundOffsetX.value
                                isDragging = true
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                activeDragX = (activeDragX + dragAmount).coerceIn(-dragThresholdPx, dragThresholdPx)
                            },
                            onDragEnd = {
                                val finalX = activeDragX
                                when {
                                    finalX <= -dragThresholdPx * 0.7f -> onSkipNext()
                                    finalX >= dragThresholdPx * 0.7f -> onSkipPrevious()
                                }
                                scope.launch {
                                    reboundOffsetX.snapTo(finalX)
                                    isDragging = false
                                    reboundOffsetX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 400f))
                                }
                            },
                            onDragCancel = {
                                val finalX = activeDragX
                                scope.launch {
                                    reboundOffsetX.snapTo(finalX)
                                    isDragging = false
                                    reboundOffsetX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 400f))
                                }
                            },
                        )
                    },
            contentAlignment = Alignment.Center,
        ) {
            content()

            AnimatedVisibility(
                visible = showBackwardSeekFeedback,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(300)),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp),
            ) {
                Text(
                    text = "-10s",
                    color = Color.White,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            AnimatedVisibility(
                visible = showForwardSeekFeedback,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(300)),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 24.dp),
            ) {
                Text(
                    text = "+10s",
                    color = Color.White,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}
