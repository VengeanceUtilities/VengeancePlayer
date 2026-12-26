package moe.rukamori.archivetune.ui.component.shimmer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import moe.rukamori.archivetune.constants.GridThumbnailHeight
import moe.rukamori.archivetune.constants.ListThumbnailSize
import moe.rukamori.archivetune.ui.vengeance.HelioxDesignTokens
import moe.rukamori.archivetune.ui.vengeance.LocalBackdropHazeState
import moe.rukamori.archivetune.ui.vengeance.UiSurfaceRole
import moe.rukamori.archivetune.ui.vengeance.helioxLiquidGlass

/**
 * Glassmorphic vertical skeleton card aligned with [HelioxDesignTokens] radii and surface styles.
 */
@Composable
fun HelioxSkeletonCard(
    modifier: Modifier = Modifier,
    fillMaxWidth: Boolean = false,
    width: Dp = GridThumbnailHeight + 28.dp,
    shape: Shape = RoundedCornerShape(HelioxDesignTokens.Radii.Card),
) {
    val cardModifier =
        if (fillMaxWidth) {
            modifier.fillMaxWidth()
        } else {
            modifier.width(width)
        }
    val blockColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val subBlockColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    Box(
        modifier =
            cardModifier
                .clip(shape)
                .helioxLiquidGlass(
                    shape = shape,
                    role = UiSurfaceRole.CARD,
                    hazeState = LocalBackdropHazeState.current,
                ).padding(HelioxDesignTokens.Spacing.Md),
    ) {
        ShimmerHost(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(HelioxDesignTokens.Radii.Medium))
                        .background(blockColor),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.78f)
                        .height(14.dp)
                        .clip(RoundedCornerShape(HelioxDesignTokens.Radii.Small))
                        .background(blockColor),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(0.52f)
                        .height(11.dp)
                        .clip(RoundedCornerShape(HelioxDesignTokens.Radii.Small))
                        .background(subBlockColor),
            )
        }
    }
}

/**
 * Glassmorphic horizontal list-row skeleton placeholder for feeds, history, playlists, and downloads.
 */
@Composable
fun HelioxSkeletonRowCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(HelioxDesignTokens.Radii.Medium),
) {
    val blockColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val subBlockColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .helioxLiquidGlass(
                    shape = shape,
                    role = UiSurfaceRole.CARD,
                    hazeState = LocalBackdropHazeState.current,
                ).padding(horizontal = HelioxDesignTokens.Spacing.Md, vertical = 10.dp),
    ) {
        ShimmerHost(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(HelioxDesignTokens.Spacing.Md),
            ) {
                Box(
                    modifier =
                        Modifier
                            .size(ListThumbnailSize)
                            .clip(RoundedCornerShape(HelioxDesignTokens.Radii.Small))
                            .background(blockColor),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.68f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(HelioxDesignTokens.Radii.ExtraSmall))
                                .background(blockColor),
                    )
                    Box(
                        modifier =
                            Modifier
                                .fillMaxWidth(0.42f)
                                .height(11.dp)
                                .clip(RoundedCornerShape(HelioxDesignTokens.Radii.ExtraSmall))
                                .background(subBlockColor),
                    )
                }
            }
        }
    }
}

/**
 * Structured full-screen feed skeleton for Home and similar multi-section screens.
 */
@Composable
fun HelioxFeedSkeleton(
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val blockColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.20f)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(HelioxDesignTokens.Spacing.Md),
        userScrollEnabled = false,
    ) {
        item(key = "heliox_feed_chips", contentType = "skeleton_chips") {
            ShimmerHost(modifier = Modifier.padding(horizontal = HelioxDesignTokens.Spacing.Lg, vertical = 4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(HelioxDesignTokens.Spacing.Sm)) {
                    listOf(72.dp, 88.dp, 64.dp, 96.dp).forEach { chipWidth ->
                        Box(
                            modifier =
                                Modifier
                                    .width(chipWidth)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(HelioxDesignTokens.Radii.Pill))
                                    .background(blockColor),
                        )
                    }
                }
            }
        }

        item(key = "heliox_feed_header_1", contentType = "skeleton_header") {
            ShimmerHost(modifier = Modifier.padding(horizontal = HelioxDesignTokens.Spacing.Lg)) {
                Box(
                    modifier =
                        Modifier
                            .width(148.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(HelioxDesignTokens.Radii.ExtraSmall))
                            .background(blockColor),
                )
            }
        }

        item(key = "heliox_feed_cards", contentType = "skeleton_card_row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = HelioxDesignTokens.Spacing.Lg),
                horizontalArrangement = Arrangement.spacedBy(HelioxDesignTokens.Spacing.Md),
                userScrollEnabled = false,
            ) {
                items(
                    count = 4,
                    key = { index -> "heliox_feed_card_$index" },
                    contentType = { "skeleton_card" },
                ) {
                    HelioxSkeletonCard(width = 156.dp)
                }
            }
        }

        item(key = "heliox_feed_header_2", contentType = "skeleton_header") {
            ShimmerHost(modifier = Modifier.padding(start = HelioxDesignTokens.Spacing.Lg, end = HelioxDesignTokens.Spacing.Lg, top = 4.dp)) {
                Box(
                    modifier =
                        Modifier
                            .width(172.dp)
                            .height(22.dp)
                            .clip(RoundedCornerShape(HelioxDesignTokens.Radii.ExtraSmall))
                            .background(blockColor),
                )
            }
        }

        items(
            count = 5,
            key = { index -> "heliox_feed_row_$index" },
            contentType = { "skeleton_row" },
        ) {
            HelioxSkeletonRowCard(
                modifier = Modifier.padding(horizontal = HelioxDesignTokens.Spacing.Lg),
            )
        }
    }
}

/**
 * Full-screen vertical list skeleton for History, Podcasts, Downloads, and Local Songs.
 */
@Composable
fun HelioxListSkeleton(
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    rowCount: Int = 7,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
        userScrollEnabled = false,
    ) {
        items(
            count = rowCount,
            key = { index -> "heliox_list_skeleton_$index" },
            contentType = { "skeleton_row" },
        ) {
            HelioxSkeletonRowCard(
                modifier = Modifier.padding(horizontal = HelioxDesignTokens.Spacing.Lg),
            )
        }
    }
}

/**
 * Full-screen adaptive grid skeleton using [HelioxSkeletonCard].
 */
@Composable
fun HelioxGridSkeleton(
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    itemCount: Int = 8,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = GridThumbnailHeight + 24.dp),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(HelioxDesignTokens.Spacing.Sm),
        verticalArrangement = Arrangement.spacedBy(HelioxDesignTokens.Spacing.Sm),
        userScrollEnabled = false,
        modifier = modifier.fillMaxSize().padding(horizontal = HelioxDesignTokens.Spacing.Lg),
    ) {
        items(
            count = itemCount,
            key = { index -> "heliox_grid_skeleton_$index" },
            contentType = { "skeleton_card" },
        ) {
            HelioxSkeletonCard(fillMaxWidth = true)
        }
    }
}

/**
 * Horizontal shelf of glassmorphic cards for sections like Top Mixes.
 */
@Composable
fun HelioxMixRowSkeleton(
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    count: Int = 3,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        userScrollEnabled = false,
    ) {
        items(
            count = count,
            key = { index -> "heliox_mix_skeleton_$index" },
            contentType = { "skeleton_card" },
        ) {
            HelioxSkeletonCard(width = 160.dp)
        }
    }
}

/**
 * Compact inline loading footer card for paginated feeds.
 */
@Composable
fun HelioxCompactLoadingCard(
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HelioxDesignTokens.Spacing.Sm),
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = HelioxDesignTokens.Spacing.Xs),
            )
        }
        HelioxSkeletonRowCard()
    }
}
