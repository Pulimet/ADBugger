package ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

object Motion {
    val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val FAST = 150
    const val MEDIUM = 260
    const val SLOW = 420

    fun <T> fast(): FiniteAnimationSpec<T> = tween(FAST, easing = emphasized)
    fun <T> medium(): FiniteAnimationSpec<T> = tween(MEDIUM, easing = emphasized)
    fun <T> bouncy(): FiniteAnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
}
