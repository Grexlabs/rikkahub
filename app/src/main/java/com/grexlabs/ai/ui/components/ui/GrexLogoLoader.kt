package com.grexlabs.ai.ui.components.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Grex G-logo stroke loader — "Fade Draw" style.
 *
 * The G outline (same path as the launcher icon: 108 viewport, 0.55 scale)
 * draws itself in with a fade, then restarts. Stroke color follows the theme
 * (currentColor equivalent), so it adapts to dark/light automatically.
 */
@Composable
fun GrexLogoLoader(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    color: Color = MaterialTheme.colorScheme.onSurface,
    strokeWidth: Float = 7f,
    cycleMs: Int = 1800,
) {
    val path = remember { grexLogoPath() }
    val pathLength = remember(path) {
        val pm = PathMeasure()
        pm.setPath(path, false)
        pm.length
    }

    val transition = rememberInfiniteTransition(label = "grex-loader")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(cycleMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "grex-loader-progress",
    )

    val drawFraction = (progress / 0.7f).coerceIn(0f, 1f)
    val alpha = when {
        progress < 0.75f -> progress / 0.75f
        progress < 0.9f -> 1f
        else -> (1f - (progress - 0.9f) / 0.1f).coerceIn(0f, 1f)
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Loading" }
    ) {
        if (pathLength <= 0f) return@Canvas
        val scaleFactor = this.size.minDimension / 108f
        val drawn = (drawFraction * pathLength).coerceAtLeast(0.01f)
        val checkpoint = drawContext.save()
        drawContext.transform.scale(scaleFactor, scaleFactor, Offset.Zero)
        drawPath(
            path = path,
            color = color.copy(alpha = alpha),
            style = Stroke(
                width = strokeWidth,
                cap = Stroke.DefaultCap,
                join = Stroke.DefaultJoin,
                pathEffect = PathEffect.dashPathEffect(
                    intervals = floatArrayOf(drawn, pathLength),
                    phase = 0f,
                ),
            ),
        )
        drawContext.restoreToCount(checkpoint)
    }
}

/** G outline from the launcher icon: M54,20 … Z, scaled 0.55 about the center. */
private fun grexLogoPath(): Path {
    val s = 0.55f
    fun x(v: Float) = 54f + (v - 54f) * s
    fun y(v: Float) = 54f + (v - 54f) * s
    return Path().apply {
        moveTo(x(54f), y(20f))
        cubicTo(x(35.2f), y(20f), x(20f), y(35.2f), x(20f), y(54f))
        cubicTo(x(20f), y(72.8f), x(35.2f), y(88f), x(54f), y(88f))
        cubicTo(x(72.8f), y(88f), x(88f), y(72.8f), x(88f), y(54f))
        lineTo(x(70f), y(54f))
        cubicTo(x(70f), y(62.8f), x(62.8f), y(70f), x(54f), y(70f))
        cubicTo(x(45.2f), y(70f), x(38f), y(62.8f), x(38f), y(54f))
        cubicTo(x(38f), y(45.2f), x(45.2f), y(38f), x(54f), y(38f))
        lineTo(x(88f), y(38f))
        cubicTo(x(88f), y(29.2f), x(72.8f), y(20f), x(54f), y(20f))
        close()
    }
}
