/*
 * ArchiveTune (2026)
 * © Rukamori — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.component

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.chrisbanes.haze.HazeState
import moe.rukamori.archivetune.constants.UiSurfaceStyle
import moe.rukamori.archivetune.ui.vengeance.UiSurfaceRole
import moe.rukamori.archivetune.ui.vengeance.helioxLiquidGlass

val isGlassBackgroundSupported: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

@Composable
fun FloatingBarGlassBackground(
    hazeState: HazeState,
    shape: RoundedCornerShape,
    pureBlack: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier.helioxLiquidGlass(
                shape = shape,
                role = UiSurfaceRole.BOTTOM_BAR,
                hazeState = hazeState,
                pureBlack = pureBlack,
                styleOverride = UiSurfaceStyle.LIQUID_GLASS,
            ),
    )
}
