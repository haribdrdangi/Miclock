package com.example.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring

/**
 * Spring physics tokens for hardware slide-latch motion and crisp surface transitions.
 */
object ExpressiveMotion {
    fun <T> spatialDefault(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 360f,
    )

    fun <T> spatialFast(): SpringSpec<T> = spring(
        dampingRatio = 0.65f,
        stiffness = 580f,
    )

    fun <T> spatialSlow(): SpringSpec<T> = spring(
        dampingRatio = 0.78f,
        stiffness = 210f,
    )

    fun <T> effectsDefault(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 600f,
    )
}
