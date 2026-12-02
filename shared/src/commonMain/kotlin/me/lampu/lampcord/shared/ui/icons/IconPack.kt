package me.lampu.lampcord.shared.ui.icons

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.vector.ImageVector
import me.lampu.lampcord.shared.settings.IconPack

val LocalIconPack = staticCompositionLocalOf { IconPack.DISCORD }

@Composable
fun ProvideIconPack(pack: IconPack, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIconPack provides pack, content = content)
}

interface IconSet {
    fun resolve(name: String, material: ImageVector, discord: ImageVector? = null): ImageVector
}

@Composable
fun icon(material: ImageVector, discord: ImageVector = material): ImageVector =
    when (LocalIconPack.current) {
        IconPack.MATERIAL,
        IconPack.MD3_LEGACY,
        IconPack.MD3_ROUNDED -> material
        else -> discord
    }
