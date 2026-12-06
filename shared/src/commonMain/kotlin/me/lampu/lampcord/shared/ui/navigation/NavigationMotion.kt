package me.lampu.lampcord.shared.ui.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.TransformOrigin

@Immutable
class NavigationMotion internal constructor(
    private val scheme: MotionScheme,
    val enabled: Boolean = true,
) {
    internal val effectsSpec = scheme.fastEffectsSpec<Float>()
    internal val spatialSpec = scheme.defaultSpatialSpec<Float>()
    internal val fastSpatialSpec = scheme.fastSpatialSpec<Float>()

    val popupEnter: EnterTransition
        get() = if (enabled) fadeIn(effectsSpec) + scaleIn(spatialSpec, initialScale = 0.9f) else EnterTransition.None
    val popupExit: ExitTransition
        get() = if (enabled) fadeOut(effectsSpec) + scaleOut(spatialSpec, targetScale = 0.9f) else ExitTransition.None

    fun transition(isPop: Boolean = false): ContentTransform =
        if (enabled) {
            val enterScale = if (isPop) 1.0f else 0.92f
            val exitScale = if (isPop) 0.92f else 1.08f
            val enter = scaleIn(spatialSpec, initialScale = enterScale, transformOrigin = TransformOrigin.Center) + fadeIn(effectsSpec)
            val exit = scaleOut(spatialSpec, targetScale = exitScale, transformOrigin = TransformOrigin.Center) + fadeOut(scheme.fastEffectsSpec<Float>())
            enter togetherWith exit
        } else {
            EnterTransition.None togetherWith ExitTransition.None
        }
}

@Composable
fun rememberNavigationMotion(): NavigationMotion {
    val scheme = MaterialTheme.motionScheme
    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f
    return remember(scheme, scale) { NavigationMotion(scheme, scale > 0f) }
}
