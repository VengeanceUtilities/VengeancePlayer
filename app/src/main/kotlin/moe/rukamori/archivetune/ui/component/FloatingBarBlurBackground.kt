/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.component

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import moe.rukamori.archivetune.ui.vengeance.HelioxDepthElevated
import moe.rukamori.archivetune.ui.vengeance.LocalBlurRadius
import moe.rukamori.archivetune.ui.vengeance.LocalDisableBlur
import moe.rukamori.archivetune.ui.vengeance.UiSurfaceRole
import moe.rukamori.archivetune.ui.vengeance.helioxLiquidGlass

@Composable
fun FloatingBarBlurBackground(
    hazeState: HazeState,
    isAcrylic: Boolean,
    pureBlack: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RectangleShape,
) {
    val disableBlur = LocalDisableBlur.current
    val configuredBlurRadius = LocalBlurRadius.current
    val surfaceColor = if (pureBlack) Color.Black else HelioxDepthElevated

    if (disableBlur || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
        Box(
            modifier =
                modifier.helioxLiquidGlass(
                    shape = shape,
                    role = UiSurfaceRole.BOTTOM_BAR,
                    hazeState = null,
                    baseColor = surfaceColor,
                    pureBlack = pureBlack,
                    useBackdropRefraction = false,
                ),
        )
        return
    }

    val hazeInput = remember(hazeState) { HazeInput.Sources(hazeState) }
    val targetBlur =
        if (isAcrylic) {
            (configuredBlurRadius * 0.65f).coerceIn(16f, 40f).dp
        } else {
            (configuredBlurRadius * 0.25f).coerceIn(6f, 16f).dp
        }
    val blurStyle =
        remember(isAcrylic, surfaceColor, targetBlur) {
            HazeBlurStyle {
                backgroundColor(surfaceColor)
                blurRadius(targetBlur)
                noiseFactor(if (isAcrylic) 0.12f else 0f)
                colorEffects(
                    listOf(
                        HazeColorEffect.tint(surfaceColor.copy(alpha = if (isAcrylic) 0.72f else 0.56f)),
                    ),
                )
                fallbackColorEffect(HazeColorEffect.tint(surfaceColor))
            }
        }
    Box(
        modifier =
            modifier.hazeBlur(
                input = hazeInput,
                style = blurStyle,
                expandLayerBounds = true,
            ),
    )
}
