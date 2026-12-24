package moe.rukamori.archivetune.ui.vengeance

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import moe.rukamori.archivetune.LocalAnimationsDisabled
import moe.rukamori.archivetune.playback.PlayerConnection
import moe.rukamori.archivetune.ui.utils.highRes

val VengeanceVoidBlack = Color(0xFF06070A)
val VengeanceGlassSpecularDefault = Color(0xFFE6E6E6)

@Immutable
data class CoverGlassPalette(
    val ambientDark: Color,
    val ambientSecondary: Color,
    val vibrantAccent: Color,
    val specularTint: Color,
) {
    companion object {
        val Default =
            CoverGlassPalette(
                ambientDark = VengeanceVoidBlack,
                ambientSecondary = VengeanceVoidBlack,
                vibrantAccent = Color.White,
                specularTint = VengeanceGlassSpecularDefault,
            )
    }
}

val LocalCoverGlassPalette = staticCompositionLocalOf { CoverGlassPalette.Default }

suspend fun extractCoverGlassPalette(bitmap: Bitmap): CoverGlassPalette =
    withContext(Dispatchers.Default) {
        val safeBitmap =
            if (bitmap.config == Bitmap.Config.HARDWARE) {
                bitmap.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                bitmap
            } ?: return@withContext CoverGlassPalette.Default

        try {
            val palette =
                Palette
                    .from(safeBitmap)
                    .maximumColorCount(16)
                    .generate()

            val sortedSwatches = palette.swatches.sortedByDescending { it.population }
            if (sortedSwatches.isEmpty()) {
                return@withContext CoverGlassPalette.Default
            }

            val darkPrimarySwatch =
                palette.darkMutedSwatch
                    ?: palette.darkVibrantSwatch
                    ?: sortedSwatches.first()

            val hsv1 = FloatArray(3)
            AndroidColor.colorToHSV(darkPrimarySwatch.rgb, hsv1)
            hsv1[1] = hsv1[1].coerceAtLeast(0.35f)
            hsv1[2] = hsv1[2].coerceAtMost(0.14f)
            val tintedDark = Color(AndroidColor.HSVToColor(hsv1))
            val ambientDark = lerp(VengeanceVoidBlack, tintedDark, 0.7f)

            val secondarySwatch =
                sortedSwatches.drop(1).maxByOrNull { it.population }
                    ?: darkPrimarySwatch
            val hsv2 = FloatArray(3)
            AndroidColor.colorToHSV(secondarySwatch.rgb, hsv2)
            hsv2[2] = hsv2[2].coerceAtMost(0.18f)
            val ambientSecondary = Color(AndroidColor.HSVToColor(hsv2))

            val accentSwatch =
                palette.vibrantSwatch
                    ?: palette.lightVibrantSwatch
                    ?: sortedSwatches.first()
            val hsv3 = FloatArray(3)
            AndroidColor.colorToHSV(accentSwatch.rgb, hsv3)
            hsv3[2] = hsv3[2].coerceAtLeast(0.45f)
            val vibrantAccent = Color(AndroidColor.HSVToColor(hsv3))

            val specularTint = lerp(Color.White, vibrantAccent, 0.1f)

            CoverGlassPalette(
                ambientDark = ambientDark,
                ambientSecondary = ambientSecondary,
                vibrantAccent = vibrantAccent,
                specularTint = specularTint,
            )
        } finally {
            if (safeBitmap !== bitmap && !safeBitmap.isRecycled) {
                safeBitmap.recycle()
            }
        }
    }

@Composable
fun rememberCoverGlassPalette(playerConnection: PlayerConnection?): CoverGlassPalette {
    val context = LocalContext.current
    val disableAnimations = LocalAnimationsDisabled.current
    val mediaMetadata by playerConnection?.mediaMetadata?.collectAsState()
        ?: remember { mutableStateOf(null) }

    val cache = remember { LinkedHashMap<String, CoverGlassPalette>(32, 0.75f, true) }
    var targetPalette by remember { mutableStateOf(CoverGlassPalette.Default) }

    val artworkUrl = mediaMetadata?.thumbnailUrl?.highRes()
    val trackKey = mediaMetadata?.id?.takeIf { it.isNotBlank() } ?: artworkUrl.orEmpty()

    LaunchedEffect(trackKey, artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            targetPalette = CoverGlassPalette.Default
            return@LaunchedEffect
        }
        cache[trackKey]?.let { cached ->
            targetPalette = cached
            return@LaunchedEffect
        }

        val request =
            ImageRequest
                .Builder(context)
                .data(artworkUrl)
                .size(128, 128)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()

        val result =
            runCatching {
                withContext(Dispatchers.IO) {
                    context.imageLoader.execute(request)
                }
            }.getOrNull()

        val bitmap = result?.image?.toBitmap()
        val extracted =
            if (bitmap != null) {
                extractCoverGlassPalette(bitmap)
            } else {
                CoverGlassPalette.Default
            }

        if (cache.size >= 48) {
            val oldestKey = cache.keys.firstOrNull()
            if (oldestKey != null) cache.remove(oldestKey)
        }
        cache[trackKey] = extracted
        targetPalette = extracted
    }

    val colorSpec = if (disableAnimations) snap<Color>() else tween<Color>(durationMillis = 550)
    val ambientDark by animateColorAsState(targetPalette.ambientDark, colorSpec, label = "coverAmbientDark")
    val ambientSecondary by animateColorAsState(targetPalette.ambientSecondary, colorSpec, label = "coverAmbientSecondary")
    val vibrantAccent by animateColorAsState(targetPalette.vibrantAccent, colorSpec, label = "coverVibrantAccent")
    val specularTint by animateColorAsState(targetPalette.specularTint, colorSpec, label = "coverSpecularTint")

    return CoverGlassPalette(
        ambientDark = ambientDark,
        ambientSecondary = ambientSecondary,
        vibrantAccent = vibrantAccent,
        specularTint = specularTint,
    )
}
