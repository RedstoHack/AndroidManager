package com.androidmanager.ui.icon

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import com.androidmanager.data.IconColors

enum class LogoShape { NONE, CIRCLE, SQUIRCLE, SQUARE }

private val gearPaths: List<Path> by lazy {
    GearGeometry.gears.map { g ->
        PathParser().parsePathString(g.path).toPath().apply { fillType = PathFillType.EvenOdd }
    }
}

/**
 * The app logo: three interlocking gears. Optionally spins (gears rotate with correct
 * gear ratios, the big one clockwise and the two small ones counter-clockwise).
 */
@Composable
fun GearLogo(
    colors: IconColors,
    modifier: Modifier = Modifier,
    shape: LogoShape = LogoShape.CIRCLE,
    spinning: Boolean = false,
    periodMs: Int = 6000,
) {
    val angle = if (spinning) {
        val t = rememberInfiniteTransition(label = "gears")
        val a by t.animateFloat(
            initialValue = 0f, targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart),
            label = "gearAngle"
        )
        a
    } else 0f
    val paths = remember { gearPaths }
    val bg = Color(colors.bg)
    val gearColors = listOf(Color(colors.gear1), Color(colors.gear2), Color(colors.gear3))
    val bigTeeth = GearGeometry.gears.first().teeth.toFloat()

    Canvas(modifier) {
        val side = size.minDimension
        val left = (size.width - side) / 2f
        val top = (size.height - side) / 2f
        when (shape) {
            LogoShape.CIRCLE -> drawCircle(bg, radius = side / 2f, center = Offset(left + side / 2f, top + side / 2f))
            LogoShape.SQUIRCLE -> drawRoundRect(bg, Offset(left, top), Size(side, side), CornerRadius(side * 0.28f))
            LogoShape.SQUARE -> drawRect(bg, Offset(left, top), Size(side, side))
            LogoShape.NONE -> Unit
        }
        val s = side / 108f
        // for transparent logos zoom in a bit so the gears fill the area
        val zoom = if (shape == LogoShape.NONE) 1.45f else 1f
        withTransform({
            translate(left + side / 2f, top + side / 2f)
            scale(s * zoom, s * zoom, pivot = Offset.Zero)
            translate(-54f, -54f)
        }) {
            GearGeometry.gears.forEachIndexed { i, g ->
                val ratio = if (i == 0) 1f else -(bigTeeth / g.teeth)
                withTransform({
                    translate(g.cx, g.cy)
                    rotate(g.rotation + angle * ratio, pivot = Offset.Zero)
                    scale(GearGeometry.SCALE, GearGeometry.SCALE, pivot = Offset.Zero)
                }) {
                    drawPath(paths[i], gearColors[i])
                }
            }
        }
    }
}
