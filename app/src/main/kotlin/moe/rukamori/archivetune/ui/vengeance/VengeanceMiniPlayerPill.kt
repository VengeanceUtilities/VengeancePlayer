package moe.rukamori.archivetune.ui.vengeance

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import moe.rukamori.archivetune.link.VengeanceLinkRemoteState
import moe.rukamori.archivetune.utils.makeTimeString
import kotlin.math.roundToLong
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.LocalPlayerConnection
import moe.rukamori.archivetune.R
import moe.rukamori.archivetune.constants.FloatingBarJunctionCornerRadius
import moe.rukamori.archivetune.constants.FloatingBarOuterCornerRadius
import moe.rukamori.archivetune.constants.NavigationBarHorizontalPadding
import moe.rukamori.archivetune.constants.NavigationBarMaxWidth
import moe.rukamori.archivetune.constants.NavigationBarMode
import moe.rukamori.archivetune.constants.SwipeSensitivityKey
import moe.rukamori.archivetune.constants.SwipeThumbnailKey
import moe.rukamori.archivetune.extensions.togglePlayPause
import moe.rukamori.archivetune.playback.VengeanceAudioBassAnalyzer
import moe.rukamori.archivetune.ui.player.rememberOfflineArtworkImageRequest
import moe.rukamori.archivetune.ui.utils.highRes
import moe.rukamori.archivetune.utils.isLocalMediaId
import moe.rukamori.archivetune.utils.rememberPreference
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin

private val VengeancePillTitleColor = Color(0xFFF6F6FC)
private val VengeancePillSubtitleColor = Color(0xFF9E9FA8)
private val VengeancePillCornerRadius = HelioxDesignTokens.Radii.Large

private val VengeanceHeartFilled: ImageVector by lazy {
    ImageVector.Builder(
        name = "VengeanceHeartFilled",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.White),
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 21f)
            lineTo(5f, 13.5f)
            curveTo(2f, 10f, 3.5f, 4f, 8.5f, 4f)
            curveTo(10.5f, 4f, 11.5f, 5.5f, 12f, 7f)
            curveTo(12.5f, 5.5f, 13.5f, 4f, 15.5f, 4f)
            curveTo(20.5f, 4f, 22f, 10f, 19f, 13.5f)
            close()
        }
    }.build()
}

private val VengeanceHeartOutline: ImageVector by lazy {
    ImageVector.Builder(
        name = "VengeanceHeartOutline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 21f)
            lineTo(5f, 13.5f)
            curveTo(2f, 10f, 3.5f, 4f, 8.5f, 4f)
            curveTo(10.5f, 4f, 11.5f, 5.5f, 12f, 7f)
            curveTo(12.5f, 5.5f, 13.5f, 4f, 15.5f, 4f)
            curveTo(20.5f, 4f, 22f, 10f, 19f, 13.5f)
            close()
        }
    }.build()
}

@Composable
fun LikeHeartButton(
    isLiked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    palette: CoverGlassPalette = LocalCoverGlassPalette.current,
) {
    val haptic = LocalHapticFeedback.current
    val disableAnimations = LocalAnimationsDisabled.current
    val currentOnClick by rememberUpdatedState(onClick)
    val burstProgress = remember { Animatable(0f) }
    var previousLiked by remember { mutableStateOf(isLiked) }

    LaunchedEffect(isLiked, disableAnimations) {
        if (isLiked && !previousLiked && !disableAnimations) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(1f, tween(durationMillis = 480))
        } else {
            burstProgress.snapTo(0f)
        }
        previousLiked = isLiked
    }

    val likeScale by animateFloatAsState(
        targetValue = if (burstProgress.value in 0.01f..0.99f) 1.22f else 1f,
        animationSpec =
            if (disableAnimations) {
                snap()
            } else {
                spring(dampingRatio = 0.5f, stiffness = 500f)
            },
        label = "LikeScale",
    )

    val interactionSource = remember { MutableInteractionSource() }
    val likeContentDesc = stringResource(if (isLiked) R.string.action_remove_like else R.string.action_like)

    Box(
        modifier =
            modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = likeScale
                    scaleY = likeScale
                }.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = false, radius = 22.dp),
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnClick()
                    },
                ).semantics { contentDescription = likeContentDesc },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val progress = burstProgress.value
            if (progress > 0f && progress < 1f) {
                val radius = size.width * 0.45f * progress
                val fade = 1f - progress
                val dotRadius = size.width * 0.055f * fade
                val cx = size.width / 2f
                val cy = size.height / 2f
                for (i in 0 until 6) {
                    val angle = (progress * PI / 4.0) + (i * (2.0 * PI / 6.0))
                    val x = cx + cos(angle).toFloat() * radius
                    val y = cy + sin(angle).toFloat() * radius
                    val dotColor = if (i % 2 == 0) palette.vibrantAccent else palette.specularTint
                    drawCircle(
                        color = dotColor.copy(alpha = fade),
                        radius = dotRadius,
                        center = Offset(x, y),
                    )
                }
            }
        }
        Icon(
            imageVector = if (isLiked) VengeanceHeartFilled else VengeanceHeartOutline,
            contentDescription = null,
            tint = if (isLiked) palette.vibrantAccent else Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
fun MiniEqBars(
    isPlaying: Boolean,
    bassLevelState: State<Float>,
    barCount: Int = 3,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val disableAnimations = LocalAnimationsDisabled.current
    val eqTimeState: State<Float> =
        if (disableAnimations || !isPlaying) {
            remember { mutableFloatStateOf(0f) }
        } else {
            val transition = rememberInfiniteTransition(label = "EqAnim")
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 100f,
                animationSpec =
                    infiniteRepeatable(
                        animation = tween(durationMillis = 20_000, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse,
                    ),
                label = "EqTime",
            )
        }

    val playActivityState =
        animateFloatAsState(
            targetValue = if (isPlaying) 1f else 0f,
            animationSpec =
                if (disableAnimations) {
                    snap()
                } else {
                    spring(dampingRatio = 0.8f, stiffness = 200f)
                },
            label = "PlayState",
        )

    // Keep state reads strictly inside Canvas draw scope so 60Hz FFT updates cause 0 recompositions.
    Canvas(modifier = modifier) {
        val barWidth = size.width / ((barCount * 2f) - 1f)
        val minBarHeight = 2.dp.toPx()
        val bass = bassLevelState.value
        val t = eqTimeState.value
        val activeScale = playActivityState.value

        for (i in 0 until barCount) {
            val wave = (sin(t * 6f + (PI / barCount) * i).toFloat() * 0.5f) + 0.5f
            val level =
                if (bass > 0.02f) {
                    (bass * 0.65f + wave * 0.35f).coerceIn(0f, 1f)
                } else {
                    wave
                }
            val barHeight = minBarHeight + (size.height - minBarHeight) * level * activeScale
            val left = (barWidth * 2f) * i
            val top = size.height - barHeight
            val corner = barWidth / 2f
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(corner, corner),
            )
        }
    }
}

@Composable
fun PlayPauseMorphButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    touchSize: Dp = 48.dp,
    palette: CoverGlassPalette = LocalCoverGlassPalette.current,
) {
    val haptic = LocalHapticFeedback.current
    val disableAnimations = LocalAnimationsDisabled.current
    val currentOnClick by rememberUpdatedState(onClick)
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val morphProgressState =
        animateFloatAsState(
            targetValue = if (isPlaying) 1f else 0f,
            animationSpec =
                if (disableAnimations) {
                    snap()
                } else {
                    spring(dampingRatio = 0.68f, stiffness = 380f)
                },
            label = "PlayPauseMorph",
        )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.85f else 1f,
        animationSpec =
            if (disableAnimations) {
                snap()
            } else {
                spring(dampingRatio = 0.6f, stiffness = 400f)
            },
        label = "ButtonScale",
    )
    val glowAlphaState =
        animateFloatAsState(
            targetValue = if (isPlaying) 0.35f else 0f,
            animationSpec = if (disableAnimations) snap() else tween(400),
            label = "GlowAlpha",
        )

    val cdText = stringResource(if (isPlaying) R.string.widget_pause else R.string.play)
    val morphPath = remember { Path() }

    Box(
        modifier =
            modifier
                .size(touchSize)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                }.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = false, radius = 24.dp),
                    role = Role.Button,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnClick()
                    },
                ).semantics {
                    role = Role.Button
                    contentDescription = cdText
                },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(44.dp)) {
            val scale = size.width / 24f
            val glowAlpha = glowAlphaState.value
            if (glowAlpha > 0f) {
                drawCircle(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(palette.vibrantAccent.copy(alpha = glowAlpha), Color.Transparent),
                        ),
                    radius = size.width * 0.62f,
                )
            }

            val m = morphProgressState.value

            // Morph two quads cleanly between a unified Play triangle (m=0) and Pause bars (m=1).
            val p1LeftTop = Offset(7f * scale, 5f * scale)
            val p1LeftBot = Offset(7f * scale, 19f * scale)

            val bar1RightTop = lerpOffset(Offset(13f * scale, 9.5f * scale), Offset(11f * scale, 5f * scale), m)
            val bar1RightBot = lerpOffset(Offset(13f * scale, 14.5f * scale), Offset(11f * scale, 19f * scale), m)

            val bar2LeftTop = lerpOffset(Offset(13f * scale, 9.5f * scale), Offset(13f * scale, 5f * scale), m)
            val bar2LeftBot = lerpOffset(Offset(13f * scale, 14.5f * scale), Offset(13f * scale, 19f * scale), m)
            val bar2RightTop = lerpOffset(Offset(19f * scale, 12f * scale), Offset(17f * scale, 5f * scale), m)
            val bar2RightBot = lerpOffset(Offset(19f * scale, 12f * scale), Offset(17f * scale, 19f * scale), m)

            morphPath.reset()
            morphPath.moveTo(p1LeftTop.x, p1LeftTop.y)
            morphPath.lineTo(bar1RightTop.x, bar1RightTop.y)
            morphPath.lineTo(bar1RightBot.x, bar1RightBot.y)
            morphPath.lineTo(p1LeftBot.x, p1LeftBot.y)
            morphPath.close()

            morphPath.moveTo(bar2LeftTop.x, bar2LeftTop.y)
            morphPath.lineTo(bar2RightTop.x, bar2RightTop.y)
            morphPath.lineTo(bar2RightBot.x, bar2RightBot.y)
            morphPath.lineTo(bar2LeftBot.x, bar2LeftBot.y)
            morphPath.close()

            drawPath(path = morphPath, color = Color.White)
        }
    }
}

private fun lerpOffset(
    start: Offset,
    stop: Offset,
    fraction: Float,
): Offset = Offset(lerp(start.x, stop.x, fraction), lerp(start.y, stop.y, fraction))

@Composable
fun VengeanceMiniPlayerPill(
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    isLiked: Boolean,
    progressProvider: () -> Float,
    sourceId: String?,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    swipeEnabled: Boolean,
    swipeSensitivity: Float,
    onTogglePlayPause: () -> Unit,
    onToggleLike: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    artworkContent: @Composable BoxScope.() -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(VengeancePillCornerRadius),
    pureBlack: Boolean = false,
    onExpand: (() -> Unit)? = null,
    palette: CoverGlassPalette = LocalCoverGlassPalette.current,
) {
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val haptic = LocalHapticFeedback.current
    val disableAnimations = LocalAnimationsDisabled.current
    val scope = rememberCoroutineScope()
    val bassLevelState = VengeanceAudioBassAnalyzer.bassLevel.collectAsStateWithLifecycle()

    val currentOnSkipNext by rememberUpdatedState(onSkipNext)
    val currentOnSkipPrevious by rememberUpdatedState(onSkipPrevious)
    val currentCanSkipNext by rememberUpdatedState(canSkipNext)
    val currentCanSkipPrevious by rememberUpdatedState(canSkipPrevious)
    val currentProgressProvider by rememberUpdatedState(progressProvider)

    var activeDragX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val reboundOffsetX = remember { Animatable(0f) }

    val maxDragPx = with(density) { 88.dp.toPx() }
    val distanceThresholdPx =
        with(density) {
            (34.dp / swipeSensitivity.coerceIn(0.45f, 1.5f)).toPx()
        }
    val flingVelocityThresholdPx = with(density) { 420.dp.toPx() }
    val flingMinDistancePx = with(density) { 10.dp.toPx() }

    val baseBoxModifier =
        modifier
            .fillMaxWidth()
            .height(68.dp)
            .pointerInput(swipeEnabled, layoutDirection, distanceThresholdPx) {
                if (!swipeEnabled) return@pointerInput
                val velocityTracker = VelocityTracker()
                var crossedThresholdHaptic = false

                detectHorizontalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                        activeDragX = reboundOffsetX.value
                        isDragging = true
                        crossedThresholdHaptic = false
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val rtlSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                        val effectiveNext = dragAmount * rtlSign < 0f
                        val allowed =
                            if (effectiveNext) currentCanSkipNext else currentCanSkipPrevious
                        val resistance = if (allowed) 1f else 0.25f
                        activeDragX = (activeDragX + dragAmount * resistance).coerceIn(-maxDragPx, maxDragPx)

                        if (!crossedThresholdHaptic && allowed && abs(activeDragX) >= distanceThresholdPx) {
                            crossedThresholdHaptic = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        val finalX = activeDragX
                        val vx = velocityTracker.calculateVelocity().x
                        val rtlSign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                        val directedDx = finalX * rtlSign
                        val directedVx = vx * rtlSign

                        val triggerByDistance = abs(directedDx) >= distanceThresholdPx
                        val triggerByFling =
                            abs(directedVx) >= flingVelocityThresholdPx &&
                                abs(directedDx) >= flingMinDistancePx &&
                                sign(directedVx) == sign(directedDx)

                        if (triggerByDistance || triggerByFling) {
                            if (directedDx < 0f && currentCanSkipNext) {
                                if (!crossedThresholdHaptic) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                currentOnSkipNext()
                            } else if (directedDx > 0f && currentCanSkipPrevious) {
                                if (!crossedThresholdHaptic) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                                currentOnSkipPrevious()
                            }
                        }

                        scope.launch {
                            reboundOffsetX.snapTo(finalX)
                            isDragging = false
                            reboundOffsetX.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 450f))
                        }
                    },
                    onDragCancel = {
                        val finalX = activeDragX
                        scope.launch {
                            reboundOffsetX.snapTo(finalX)
                            isDragging = false
                            reboundOffsetX.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = 450f))
                        }
                    },
                )
            }

    val effectiveSurfaceStyle = rememberEffectiveUiSurfaceStyle()
    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 0.986f else 1f,
        animationSpec = if (disableAnimations) snap() else spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "VengeancePillDragScale",
    )
    val surfaceModifier =
        baseBoxModifier
            .graphicsLayer {
                translationX = if (isDragging) activeDragX else reboundOffsetX.value
                scaleX = dragScale
                scaleY = dragScale
            }.let { mod ->
                val pillHazeState = LocalHazeState.current ?: LocalBackdropHazeState.current
                when (effectiveSurfaceStyle) {
                    moe.rukamori.archivetune.constants.UiSurfaceStyle.MATTE -> {
                        mod
                            .clip(shape)
                            .helioxSurface(
                                shape = shape,
                                role = UiSurfaceRole.PILL,
                                baseColor = if (pureBlack) HelioxDesignTokens.Colors.PureBlackSurface else HelioxDesignTokens.Colors.DepthCard,
                                accentColor = palette.vibrantAccent,
                                pureBlack = pureBlack,
                                useBackdropRefraction = false,
                            )
                    }

                    moe.rukamori.archivetune.constants.UiSurfaceStyle.GLOSSY -> {
                        mod
                            .clip(shape)
                            .helioxSurface(
                                shape = shape,
                                role = UiSurfaceRole.PILL,
                                baseColor = if (pureBlack) HelioxDesignTokens.Colors.PureBlackSurface else palette.ambientDark,
                                accentColor = palette.vibrantAccent,
                                pureBlack = pureBlack,
                                useBackdropRefraction = false,
                            )
                    }

                    moe.rukamori.archivetune.constants.UiSurfaceStyle.LIQUID_GLASS -> {
                        mod.helioxLiquidGlass(
                            shape = shape,
                            role = UiSurfaceRole.PILL,
                            hazeState = pillHazeState,
                            baseColor = if (pureBlack) Color.Black else palette.ambientDark,
                            accentColor = palette.vibrantAccent,
                            pureBlack = pureBlack,
                        )
                    }
                }
            }.let { mod ->
                if (onExpand != null) {
                    mod.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onExpand,
                    )
                } else {
                    mod
                }
            }

    Box(modifier = surfaceModifier) {
        Row(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = HelioxDesignTokens.Spacing.Md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(HelioxDesignTokens.Radii.Small)),
                contentAlignment = Alignment.Center,
            ) {
                artworkContent()
                Box(
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.25f))
                            .padding(4.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    MiniEqBars(
                        isPlaying = isPlaying,
                        bassLevelState = bassLevelState,
                        barCount = 3,
                        barColor = palette.vibrantAccent,
                        modifier = Modifier.width(14.dp).height(10.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier =
                    Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = title,
                    color = VengeancePillTitleColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val normalizedSource = sourceId?.lowercase()
                    if (normalizedSource == "spotify") {
                        Icon(
                            painter = painterResource(R.drawable.spotify_icon),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    } else if (normalizedSource == "ytmusic") {
                        Icon(
                            painter = painterResource(R.drawable.yt_music_icon),
                            contentDescription = null,
                            tint = VengeancePillSubtitleColor,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = subtitle,
                        color = VengeancePillSubtitleColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            LikeHeartButton(
                isLiked = isLiked,
                onClick = onToggleLike,
                palette = palette,
            )

            Spacer(modifier = Modifier.width(2.dp))

            PlayPauseMorphButton(
                isPlaying = isPlaying,
                onClick = onTogglePlayPause,
                palette = palette,
            )
        }

        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .align(Alignment.BottomStart),
        ) {
            val fraction = currentProgressProvider().coerceIn(0f, 1f)
            if (fraction > 0f) {
                val radiusPx = 2.dp.toPx()
                drawRoundRect(
                    color = palette.vibrantAccent,
                    topLeft = Offset.Zero,
                    size = Size(width = size.width * fraction, height = size.height),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                )
            }
        }
    }
}

@Composable
fun VengeanceMiniPlayer(
    position: Long,
    duration: Long,
    hazeState: HazeState?,
    pureBlack: Boolean,
    navigationProximityProvider: () -> Float,
    navigationBarMode: NavigationBarMode,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    val swipeSensitivity by rememberPreference(SwipeSensitivityKey, 0.73f)
    val swipeThumbnail by rememberPreference(SwipeThumbnailKey, true)

    val metadata = mediaMetadata ?: return
    val currentPosition by rememberUpdatedState(position)
    val currentDuration by rememberUpdatedState(duration)

    val proximity =
        if (navigationBarMode == NavigationBarMode.CONNECTED) {
            navigationProximityProvider().coerceIn(0f, 1f)
        } else {
            0f
        }
    val miniPlayerShape =
        remember(proximity) {
            RoundedCornerShape(
                topStart = lerp(VengeancePillCornerRadius.value, FloatingBarOuterCornerRadius.value, proximity).dp,
                topEnd = lerp(VengeancePillCornerRadius.value, FloatingBarOuterCornerRadius.value, proximity).dp,
                bottomStart = lerp(VengeancePillCornerRadius.value, FloatingBarJunctionCornerRadius.value, proximity).dp,
                bottomEnd = lerp(VengeancePillCornerRadius.value, FloatingBarJunctionCornerRadius.value, proximity).dp,
            )
        }
    val constrainToNavigationWidth by remember(navigationProximityProvider, navigationBarMode) {
        derivedStateOf {
            navigationBarMode == NavigationBarMode.CONNECTED && navigationProximityProvider() > 0f
        }
    }

    val subtitle =
        remember(metadata.artists, metadata.album?.title) {
            metadata.artists
                .joinToString(", ") { it.name }
                .ifBlank { metadata.album?.title.orEmpty() }
        }
    val sourceId =
        when {
            !metadata.spotifyTrackId.isNullOrBlank() -> "spotify"
            metadata.id.isLocalMediaId() -> null
            else -> "ytmusic"
        }
    val artworkRequest = rememberOfflineArtworkImageRequest(metadata.thumbnailUrl?.highRes())

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = NavigationBarHorizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        VengeanceMiniPlayerPill(
            title = metadata.title,
            subtitle = subtitle,
            isPlaying = isPlaying,
            isLiked = currentSong?.song?.liked == true,
            progressProvider = {
                val dur = currentDuration
                if (dur > 0L) (currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f) else 0f
            },
            sourceId = sourceId,
            canSkipPrevious = canSkipPrevious,
            canSkipNext = canSkipNext,
            swipeEnabled = swipeThumbnail,
            swipeSensitivity = swipeSensitivity,
            onTogglePlayPause = { playerConnection.player.togglePlayPause() },
            onToggleLike = { playerConnection.toggleLike() },
            onSkipNext = { playerConnection.seekToNext() },
            onSkipPrevious = { playerConnection.seekToPrevious() },
            artworkContent = {
                if (artworkRequest != null) {
                    AsyncImage(
                        model = artworkRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                }
            },
            shape = miniPlayerShape,
            pureBlack = pureBlack,
            modifier =
                Modifier.then(
                    if (constrainToNavigationWidth) {
                        Modifier.widthIn(max = NavigationBarMaxWidth)
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

/**
 * Compact live-handoff pill displayed inside the Android shell whenever paired Vengeance Desktop
 * has an active track, letting the user inspect live playback state and take over in 1 tap.
 */
@Composable
fun VengeanceHandoffMiniPill(
    remoteState: VengeanceLinkRemoteState,
    pureBlack: Boolean,
    compact: Boolean = false,
    onContinueOnPhone: () -> Unit,
    onTogglePcPlayPause: () -> Unit,
    onOpenLinkScreen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = remoteState.track ?: return
    val tokens = LocalHelioxTokens.current
    val pillShape = RoundedCornerShape(VengeancePillCornerRadius)
    val accentColor =
        if (tokens.accentPrimary != Color.Unspecified) {
            tokens.accentPrimary
        } else {
            MaterialTheme.colorScheme.primary
        }
    val surfaceBase =
        if (pureBlack) {
            HelioxDesignTokens.Colors.PureBlackSurface
        } else {
            HelioxDesignTokens.Colors.DepthCard
        }

    var clockMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(remoteState.isPlaying, remoteState.receivedAtElapsedMs) {
        clockMs = SystemClock.elapsedRealtime()
        if (!remoteState.isPlaying) return@LaunchedEffect
        while (true) {
            delay(1000L)
            clockMs = SystemClock.elapsedRealtime()
        }
    }

    val livePosSec =
        remember(remoteState, clockMs) {
            val extra =
                if (remoteState.isPlaying) {
                    ((clockMs - remoteState.receivedAtElapsedMs).coerceAtLeast(0L)) / 1000.0
                } else {
                    0.0
                }
            val raw = (remoteState.positionSec + extra).coerceAtLeast(0.0)
            if (track.durationSec > 0) raw.coerceAtMost(track.durationSec.toDouble()) else raw
        }
    val progressFrac =
        if (track.durationSec > 0) {
            (livePosSec / track.durationSec.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            0f
        }
    val posText = remember(livePosSec.toLong()) { makeTimeString((livePosSec * 1000.0).roundToLong()) }
    val statusLine =
        remember(remoteState.deviceName, remoteState.isPlaying, track.artist, posText) {
            val device = remoteState.deviceName.ifBlank { "PC" }
            val stateWord = if (remoteState.isPlaying) "▶" else "⏸"
            val artistPart = track.artist.takeIf { it.isNotBlank() }?.let { "$it · " } ?: ""
            "$device · $stateWord $posText · $artistPart".trimEnd(' ', '·')
        }

    val pillHeight = if (compact) 48.dp else 64.dp
    val artworkSize = if (compact) 34.dp else 44.dp
    val activeHazeState = LocalHazeState.current ?: LocalBackdropHazeState.current

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = NavigationBarHorizontalPadding),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .widthIn(max = NavigationBarMaxWidth)
                    .height(pillHeight)
                    .clip(pillShape)
                    .helioxSurface(
                        shape = pillShape,
                        role = UiSurfaceRole.PILL,
                        baseColor = surfaceBase,
                        accentColor = accentColor,
                        pureBlack = pureBlack,
                        hazeState = activeHazeState,
                    ).clickable(onClick = onOpenLinkScreen),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(artworkSize)
                            .clip(RoundedCornerShape(if (compact) 10.dp else HelioxDesignTokens.Radii.Small))
                            .background(Color.White.copy(alpha = 0.06f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (track.thumbnail.isNotBlank()) {
                        AsyncImage(
                            model = track.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.desktop_windows),
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = track.title,
                        color = VengeancePillTitleColor,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = statusLine,
                        color = VengeancePillSubtitleColor,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                IconButton(
                    onClick = onTogglePcPlayPause,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        painter = painterResource(if (remoteState.isPlaying) R.drawable.pause else R.drawable.play),
                        contentDescription = stringResource(if (remoteState.isPlaying) R.string.vlink_pause_pc else R.string.vlink_play_pc),
                        tint = VengeancePillTitleColor,
                        modifier = Modifier.size(18.dp),
                    )
                }

                FilledTonalButton(
                    onClick = onContinueOnPhone,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier.height(30.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.link),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.vlink_handoff_takeover_short),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(26.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = stringResource(R.string.vlink_dismiss_handoff),
                        tint = VengeancePillSubtitleColor,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }

            if (progressFrac > 0f) {
                Canvas(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .align(Alignment.BottomStart),
                ) {
                    val radiusPx = 2.dp.toPx()
                    drawRoundRect(
                        color = accentColor,
                        topLeft = Offset.Zero,
                        size = Size(width = size.width * progressFrac, height = size.height),
                        cornerRadius = CornerRadius(radiusPx, radiusPx),
                    )
                }
            }
        }
    }
}
