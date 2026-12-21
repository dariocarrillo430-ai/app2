package com.dnaevoluciona.fotoasistente.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import com.dnaevoluciona.fotoasistente.assistant.Tuning
import com.dnaevoluciona.fotoasistente.model.Severity
import com.dnaevoluciona.fotoasistente.model.SubjectKind
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

val ColorGood = Color(0xFF4CD964)
val ColorWarn = Color(0xFFFFC107)
val ColorCrit = Color(0xFFFF5252)
val ColorInfo = Color(0xFF64B5F6)

fun severityColor(s: Severity): Color = when (s) {
    Severity.OK -> ColorGood
    Severity.INFO -> ColorInfo
    Severity.WARN -> ColorWarn
    Severity.CRITICAL -> ColorCrit
}

/**
 * Capa sobre la vista previa. Está dimensionada igual que la vista previa (4:3),
 * por lo que las coordenadas normalizadas del análisis se mapean directamente.
 */
@Composable
fun GuidanceOverlay(ui: UiState, modifier: Modifier = Modifier) {
    val pulse = rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulseValue"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // ---- Cuadrícula de tercios + puntos fuertes
        if (ui.showGrid) {
            val gridColor = Color.White.copy(alpha = 0.28f)
            for (i in 1..2) {
                drawLine(gridColor, Offset(w * i / 3f, 0f), Offset(w * i / 3f, h), 1.5.dp.toPx())
                drawLine(gridColor, Offset(0f, h * i / 3f), Offset(w, h * i / 3f), 1.5.dp.toPx())
            }
            for (ix in 1..2) for (iy in 1..2) {
                drawCircle(Color.White.copy(alpha = 0.45f), 3.dp.toPx(), Offset(w * ix / 3f, h * iy / 3f))
            }
        }

        // ---- Indicador de nivel (horizonte) en el centro
        val motion = ui.motion
        if (motion.valid) {
            val level = abs(motion.rollDeg) <= Tuning.LEVEL_OK_DEG
            val color = when {
                level -> ColorGood
                abs(motion.rollDeg) <= Tuning.LEVEL_WARN_DEG -> ColorWarn
                else -> ColorCrit
            }
            val center = Offset(w / 2f, h / 2f)
            val half = w * 0.16f
            // Referencia fija
            drawLine(
                Color.White.copy(alpha = 0.5f), Offset(center.x - half * 1.5f, center.y),
                Offset(center.x - half * 1.1f, center.y), 2.dp.toPx(), StrokeCap.Round
            )
            drawLine(
                Color.White.copy(alpha = 0.5f), Offset(center.x + half * 1.1f, center.y),
                Offset(center.x + half * 1.5f, center.y), 2.dp.toPx(), StrokeCap.Round
            )
            // Horizonte real: gira en sentido contrario al teléfono
            rotate(degrees = motion.rollDeg, pivot = center) {
                drawLine(
                    color, Offset(center.x - half, center.y), Offset(center.x + half, center.y),
                    if (level) 4.dp.toPx() else 3.dp.toPx(), StrokeCap.Round
                )
            }
        }

        val analysis = ui.analysis ?: return@Canvas

        // ---- Horizonte detectado en la imagen (guía punteada)
        val hy = analysis.horizonY
        if (ui.scene == com.dnaevoluciona.fotoasistente.model.SceneType.LANDSCAPE && hy != null &&
            analysis.horizonStrength >= Tuning.HORIZON_MIN_STRENGTH
        ) {
            val y = h * hy
            var x = 0f
            val dash = 10.dp.toPx()
            while (x < w) {
                drawLine(ColorInfo.copy(alpha = 0.6f), Offset(x, y), Offset(minOf(x + dash, w), y), 2.dp.toPx())
                x += dash * 2f
            }
        }

        // ---- Rostros secundarios
        for (f in analysis.faces) {
            box(f.box, Color.White.copy(alpha = 0.35f), 1.5.dp.toPx())
        }

        // ---- Sujeto principal y flecha al punto fuerte
        val subject = analysis.subject
        val guidance = ui.guidance
        if (subject != null) {
            val nearTarget = ui.tips.any { it.id == "thirds_ok" }
            val color = if (nearTarget) ColorGood else ColorWarn
            val dashed = subject.kind == SubjectKind.SALIENT
            box(subject.box, color, 2.5.dp.toPx(), dashed)

            val target = guidance?.target
            if (target != null) {
                val tp = Offset(w * target.x, h * target.y)
                // Marcador pulsante del punto fuerte
                drawCircle(
                    ColorGood.copy(alpha = 0.25f * pulse.value),
                    18.dp.toPx() * pulse.value, tp
                )
                drawCircle(ColorGood, 6.dp.toPx(), tp, style = Stroke(2.dp.toPx()))
                if (!nearTarget) {
                    val sp = Offset(w * subject.box.centerX(), h * subject.box.centerY())
                    arrow(sp, tp, ColorGood.copy(alpha = 0.85f))
                }
            }
        }
    }
}

private fun DrawScope.box(
    r: android.graphics.RectF,
    color: Color,
    stroke: Float,
    dashed: Boolean = false
) {
    val w = size.width
    val h = size.height
    val left = (r.left * w).coerceIn(0f, w)
    val top = (r.top * h).coerceIn(0f, h)
    val right = (r.right * w).coerceIn(0f, w)
    val bottom = (r.bottom * h).coerceIn(0f, h)
    if (right <= left || bottom <= top) return
    val style = if (dashed) {
        Stroke(
            width = stroke,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f))
        )
    } else Stroke(width = stroke)
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(right - left, bottom - top),
        cornerRadius = CornerRadius(10.dp.toPx()),
        style = style
    )
}

private fun DrawScope.arrow(from: Offset, to: Offset, color: Color) {
    val len = hypot(to.x - from.x, to.y - from.y)
    if (len < 24.dp.toPx()) return
    val angle = atan2(to.y - from.y, to.x - from.x)
    val head = 12.dp.toPx()
    val end = Offset(to.x - cos(angle) * 8.dp.toPx(), to.y - sin(angle) * 8.dp.toPx())
    drawLine(color, from, end, 3.dp.toPx(), StrokeCap.Round)
    val a1 = angle + Math.PI.toFloat() * 0.85f
    val a2 = angle - Math.PI.toFloat() * 0.85f
    drawLine(color, end, Offset(end.x + cos(a1) * head, end.y + sin(a1) * head), 3.dp.toPx(), StrokeCap.Round)
    drawLine(color, end, Offset(end.x + cos(a2) * head, end.y + sin(a2) * head), 3.dp.toPx(), StrokeCap.Round)
}
