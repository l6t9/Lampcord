package me.lampu.lampcord.shared.ui.utils

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.RoundedPolygon

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private val guildSelectionPolygons = listOf(
    MaterialShapes.Sunny,
    MaterialShapes.Cookie4Sided,
    MaterialShapes.Cookie6Sided,
    MaterialShapes.Cookie7Sided,
    MaterialShapes.Cookie9Sided,
    MaterialShapes.Cookie12Sided,
    MaterialShapes.Clover8Leaf,
    MaterialShapes.Puffy,
    MaterialShapes.Bun,
)

/**
 * Picks a random M3 Expressive polygon for a guild/server selection well,
 * using the same seed/rotation recipe as Metrolist's artist artwork shapes.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun guildSelectionShape(seed: String): Shape {
    val hash = seed.hashCode() and Int.MAX_VALUE
    val startAngle = ((hash / guildSelectionPolygons.size) % 8) * 45
    val polygon = guildSelectionPolygons[hash % guildSelectionPolygons.size]
    val sourcePath = polygon.toPath(startAngle = startAngle)
    return remember(polygon, startAngle) {
        FittedPolygonShape(Path().apply { addPath(sourcePath) })
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun RoundedPolygon.toPolygonShape(startAngle: Int = 0): Shape {
    val path = toPath(startAngle = startAngle)
    return remember(this, startAngle) { FittedPolygonShape(path) }
}

internal fun Path.settled(): Path = apply { getBounds() }

/** Rotation can expand polygon bounds past 0..1; fit the rotated bounds. */
internal class FittedPolygonShape(
    private val sourcePath: Path,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path().apply { addPath(sourcePath) }
        val bounds = path.getBounds()
        if (bounds.width > 0f && bounds.height > 0f && size.width > 0f && size.height > 0f) {
            val scale = minOf(size.width / bounds.width, size.height / bounds.height)
            path.translate(-bounds.center)
            path.transform(Matrix().apply { scale(scale, scale) })
            path.translate(Offset(size.width / 2f, size.height / 2f))
        }
        return Outline.Generic(path.settled())
    }
}
