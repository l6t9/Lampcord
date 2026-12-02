package me.lampu.lampcord.shared.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.lampu.lampcord.shared.settings.IconPack
import me.lampu.lampcord.shared.ui.icons.LocalIconPack
import me.lampu.lampcord.shared.ui.icons.PackIcon
import me.lampu.lampcord.shared.ui.icons.Icons

/**
 * Channel icon with Discord's private-channel treatment: the normal glyph plus a
 * lock badge in the corner. Material Symbols have no lock variants, so the badge
 * is composited on top; Discord and Themes+ packs keep their native lock art.
 */
@Composable
fun ChannelIcon(
    baseAssetName: String,
    baseFallback: ImageVector,
    lockAssetName: String,
    lockFallback: ImageVector,
    locked: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    badgeSize: Dp = 10.dp,
    badgeBackground: Color = MaterialTheme.colorScheme.surfaceContainerLow
) {
    val materialPack = when (LocalIconPack.current) {
        IconPack.MATERIAL, IconPack.MD3_LEGACY, IconPack.MD3_ROUNDED -> true
        else -> false
    }

    if (locked && materialPack) {
        Box(modifier) {
            PackIcon(
                assetName = baseAssetName,
                fallback = baseFallback,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(badgeSize)
                    .background(badgeBackground, CircleShape)
                    .padding(1.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock(),
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
    } else {
        PackIcon(
            assetName = if (locked) lockAssetName else baseAssetName,
            fallback = if (locked) lockFallback else baseFallback,
            contentDescription = contentDescription,
            tint = tint,
            modifier = modifier
        )
    }
}
