package com.dnaevoluciona.fotoasistente.assistant

import android.graphics.PointF
import com.dnaevoluciona.fotoasistente.model.DeviceMotion
import com.dnaevoluciona.fotoasistente.model.FrameAnalysis
import com.dnaevoluciona.fotoasistente.model.Guidance
import com.dnaevoluciona.fotoasistente.model.Metrics
import com.dnaevoluciona.fotoasistente.model.SceneType
import com.dnaevoluciona.fotoasistente.model.Scores
import com.dnaevoluciona.fotoasistente.model.Severity
import com.dnaevoluciona.fotoasistente.model.SubjectKind
import com.dnaevoluciona.fotoasistente.model.Tip
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

class GuidanceInput(
    val analysis: FrameAnalysis,
    val metrics: Metrics,       // métricas suavizadas
    val motion: DeviceMotion,
    val scene: SceneType,       // ya resuelta (nunca AUTO)
    val zoom: Float
)

/**
 * Motor de reglas del asistente: convierte métricas medibles en consejos de fotógrafo.
 * Cada regla corresponde a una fila de la sección 7 del documento de conocimiento.
 * Sin estado: es una función pura, fácil de probar con pruebas unitarias.
 */
object GuidanceEngine {

    private val POWER_POINTS = listOf(
        PointF(1f / 3f, 1f / 3f), PointF(2f / 3f, 1f / 3f),
        PointF(1f / 3f, 2f / 3f), PointF(2f / 3f, 2f / 3f)
    )

    /** Escena automática a partir de lo detectado (la estabiliza el ViewModel). */
    fun detectScene(a: FrameAnalysis): SceneType {
        val biggestFace = a.faces.maxOfOrNull { it.box.width() * it.box.height() } ?: 0f
        return when {
            biggestFace >= 0.03f -> SceneType.PORTRAIT
            a.faces.isNotEmpty() -> SceneType.STREET
            a.objects.any { it.width() * it.height() >= 0.08f } -> SceneType.DETAIL
            else -> SceneType.LANDSCAPE
        }
    }

    fun evaluate(input: GuidanceInput): Guidance {
        val a = input.analysis
        val m = input.metrics
        val mo = input.motion
        val scene = input.scene
        val tips = ArrayList<Tip>()
        var suggestedEv = 0f

        fun tip(id: String, sev: Severity, msg: String, lesson: String? = null, prio: Int = 0) {
            tips.add(Tip(id, sev, msg, lesson, prio))
        }

        // ------------------------------------------------------------ NIVEL
        var levelScore = 100
        var levelOk = true
        if (mo.valid) {
            val r = abs(mo.rollDeg)
            levelScore = (100f - r * 12f).toInt().coerceIn(0, 100)
            val dir = if (mo.rollDeg < 0f) "izquierda" else "derecha"
            val deg = r.roundToInt()
            when {
                r > Tuning.LEVEL_CRITICAL_DEG -> {
                    levelOk = false
                    val sev = if (scene == SceneType.LANDSCAPE) Severity.CRITICAL else Severity.WARN
                    tip("level", sev, "Horizonte torcido: gira el teléfono $deg° a la $dir", "level", 30)
                }
                r > Tuning.LEVEL_WARN_DEG -> {
                    levelOk = false
                    tip("level", Severity.WARN, "Casi nivelado: gira $deg° a la $dir", "level", 20)
                }
                r <= Tuning.LEVEL_OK_DEG -> tip("level_ok", Severity.OK, "Horizonte nivelado", "level")
            }
        }

        // ------------------------------------------------------------ EXPOSICIÓN
        var exposureScore = 100
        val hl = m.highlightsClipped
        val sh = m.shadowsClipped
        val mean = m.meanLuma
        val hlPct = (hl * 100f).roundToInt()
        exposureScore -= ((hl - 0.01f) * 400f).coerceIn(0f, 60f).toInt()
        exposureScore -= ((sh - 0.15f) * 150f).coerceIn(0f, 40f).toInt()
        if (mean < 0.2f) exposureScore -= ((0.2f - mean) * 150f).toInt()
        if (mean > 0.75f) exposureScore -= ((mean - 0.75f) * 200f).toInt()
        exposureScore = exposureScore.coerceIn(0, 100)

        val highContrast = hl > Tuning.HIGHLIGHT_WARN && sh > Tuning.SHADOW_WARN
        when {
            hl > Tuning.HIGHLIGHT_CRITICAL -> {
                suggestedEv = -1f
                tip("hl", Severity.CRITICAL,
                    "Luces quemadas ($hlPct%): baja la exposición o toca sobre la zona clara", "exposure", 40)
            }
            hl > Tuning.HIGHLIGHT_WARN -> {
                suggestedEv = -0.67f
                tip("hl", Severity.WARN,
                    "Zonas claras al límite ($hlPct%): baja un poco la exposición", "exposure", 25)
            }
        }
        if (highContrast) {
            tip("dr", Severity.INFO,
                "Escena de mucho contraste: protege las luces o cambia de ángulo/luz", "exposure", 10)
        } else if (sh > Tuning.SHADOW_WARN && mean < 0.35f && mean >= Tuning.DARK_MEAN) {
            suggestedEv = 0.67f
            tip("sh", Severity.WARN, "Sombras muy cerradas: sube la exposición o busca más luz", "exposure", 20)
        }
        if (mean < Tuning.DARK_MEAN) {
            tip("dark", Severity.WARN,
                "Escena muy oscura: apoya el teléfono y mantente quieto, o busca una fuente de luz", "light", 25)
        }
        if (mean in 0.30f..0.62f && hl <= Tuning.HIGHLIGHT_WARN && sh <= Tuning.SHADOW_WARN) {
            tip("exp_ok", Severity.OK, "Exposición equilibrada", "exposure")
        }

        // ------------------------------------------------------------ LUZ
        var lightScore = 100
        if (m.contrast < Tuning.CONTRAST_LOW && mean in 0.2f..0.8f) {
            lightScore -= 25
            tip("flat", Severity.INFO,
                "Luz plana: busca luz lateral, contraluz o espera la hora dorada", "light", 8)
        }
        if (m.warmth > 0.45f) {
            tip("warm", Severity.OK, "Tonos cálidos: aprovecha la luz lateral para dar volumen", "color")
        } else if (m.warmth < -0.45f) {
            tip("cool", Severity.INFO,
                "Dominante fría: úsala como atmósfera o busca una luz más cálida para personas", "color", 4)
        }
        a.subject?.let { s ->
            if (s.luma < 0.25f && mean - s.luma > 0.20f) {
                lightScore -= 35
                tip("backlight", Severity.WARN,
                    "Contraluz: el sujeto queda oscuro. Toca sobre él, cámbiate de lado o busca luz lateral",
                    "light", 28)
            } else if (s.luma > 0.88f) {
                lightScore -= 15
                tip("subject_bright", Severity.INFO, "El sujeto está muy claro: baja la exposición", "exposure", 6)
            }
        }
        lightScore = lightScore.coerceIn(0, 100)

        // ------------------------------------------------------------ NITIDEZ / ESTABILIDAD
        val steady = mo.gyroRate < Tuning.GYRO_STEADY
        val shaky = mo.gyroRate > Tuning.GYRO_SHAKY
        var sharpScore = ((m.sharpness / 0.7f) * 100f).toInt().coerceIn(0, 100)
        if (shaky) sharpScore = (sharpScore - 30).coerceAtLeast(0)
        if (shaky) {
            tip("shake", Severity.WARN,
                "Mucho movimiento: afirma el teléfono, codos al cuerpo y dispara al exhalar", "sharp", 22)
        } else if (m.sharpness < Tuning.SHARP_WARN && steady && mean >= Tuning.DARK_MEAN &&
            (a.subject != null || scene != SceneType.LANDSCAPE)
        ) {
            tip("blur", Severity.WARN,
                "Imagen suave: toca la pantalla sobre el sujeto para enfocar y limpia la lente", "sharp", 18)
        }
        if (input.zoom > Tuning.DIGITAL_ZOOM_FROM) {
            tip("digital_zoom", Severity.INFO,
                "Zoom digital: pierde calidad. Acércate físicamente o apoya el teléfono", "lens", 5)
        }

        // ------------------------------------------------------------ COMPOSICIÓN
        var compScore = 70
        var target: PointF? = null
        val s = a.subject
        if (s != null) {
            val box = s.box
            val area = box.width() * box.height()
            val ref = PointF(
                box.centerX(),
                if (s.kind == SubjectKind.FACE) box.top + Tuning.EYE_LINE_FRACTION * box.height() else box.centerY()
            )
            val candidates = if (scene == SceneType.PORTRAIT) POWER_POINTS.take(2) else POWER_POINTS
            val q = candidates.minByOrNull { hypot(it.x - ref.x, it.y - ref.y) } ?: candidates.first()
            val dist = hypot(q.x - ref.x, q.y - ref.y)
            compScore = (100f - dist * 250f).toInt().coerceIn(0, 100)
            val centered = abs(ref.x - 0.5f) < 0.05f && abs(ref.y - 0.5f) < 0.12f

            when {
                dist <= Tuning.POWER_POINT_NEAR -> {
                    target = q
                    tip("thirds_ok", Severity.OK, "Sujeto en un punto fuerte", "thirds")
                }
                centered && scene != SceneType.PORTRAIT -> {
                    tip("centered", Severity.INFO,
                        "Sujeto centrado: válido si buscas simetría; si no, descéntralo a un tercio",
                        "thirds", 3)
                }
                else -> {
                    target = q
                    tip("move", Severity.INFO, moveMessage(q, ref, s.kind == SubjectKind.FACE), "thirds", 12)
                }
            }

            if (s.kind == SubjectKind.FACE) {
                if (box.top < Tuning.EDGE_MARGIN) {
                    compScore -= 15
                    tip("headroom", Severity.WARN, "Sin aire sobre la cabeza: baja la cámara un poco", "portrait", 21)
                } else if (box.left < Tuning.EDGE_MARGIN || box.right > 1f - Tuning.EDGE_MARGIN ||
                    box.bottom > 1f - Tuning.EDGE_MARGIN
                ) {
                    compScore -= 15
                    tip("face_cut", Severity.WARN, "Rostro cortado por el borde: deja aire o aléjate", "portrait", 21)
                }
                if (a.faces.any { it.eyesClosed }) {
                    tip("eyes", Severity.WARN, "Ojos cerrados: espera el siguiente gesto", "portrait", 26)
                }
                if (input.zoom < 0.8f && area > 0.05f) {
                    tip("wide_face", Severity.WARN,
                        "El gran angular deforma rostros cercanos: usa 1× o 3× y aléjate", "lens", 24)
                } else if (scene == SceneType.PORTRAIT && input.zoom < 1.9f) {
                    tip("tele_portrait", Severity.INFO,
                        "Para retrato prueba 3× (≈70 mm): rasgos más favorecedores y fondo comprimido", "lens", 4)
                } else if (area < Tuning.FACE_SMALL_AREA && scene == SceneType.PORTRAIT) {
                    tip("face_small", Severity.INFO, "Rostro pequeño: acércate o usa el zoom 3×", "portrait", 7)
                }
            } else if (s.kind == SubjectKind.OBJECT) {
                if (box.left < Tuning.EDGE_MARGIN || box.right > 1f - Tuning.EDGE_MARGIN ||
                    box.top < Tuning.EDGE_MARGIN || box.bottom > 1f - Tuning.EDGE_MARGIN
                ) {
                    tip("obj_cut", Severity.INFO,
                        "El sujeto toca el borde: deja aire o corta con decisión", "geometry", 6)
                }
                if (area < Tuning.SUBJECT_SMALL_AREA && scene != SceneType.LANDSCAPE) {
                    tip("small", Severity.INFO, "Sujeto pequeño: acércate y llena el encuadre", "thirds", 7)
                }
            }
        } else {
            tip("no_subject", Severity.INFO,
                "Busca un punto de interés (primer plano, línea o persona) para dar profundidad", "depth", 2)
        }

        // Horizonte (solo paisaje)
        val hy = a.horizonY
        if (scene == SceneType.LANDSCAPE && hy != null && a.horizonStrength >= Tuning.HORIZON_MIN_STRENGTH) {
            when {
                abs(hy - 0.5f) < Tuning.HORIZON_CENTER_BAND -> {
                    compScore -= 15
                    tip("horizon_center", Severity.INFO,
                        "Horizonte al centro: llévalo al tercio inferior (cielo protagonista) o superior (suelo protagonista)",
                        "horizon", 14)
                }
                abs(hy - 1f / 3f) < 0.05f || abs(hy - 2f / 3f) < 0.05f -> {
                    compScore += 10
                    tip("horizon_ok", Severity.OK, "Horizonte en un tercio", "horizon")
                }
            }
        }
        compScore = compScore.coerceIn(0, 100)

        // ------------------------------------------------------------ TOTAL
        val total = ((exposureScore * 30 + sharpScore * 25 + compScore * 20 + levelScore * 15 + lightScore * 10) / 100f)
            .roundToInt().coerceIn(0, 100)

        val sorted = tips.sortedByDescending { it.weight }
        val blocking = sorted.any { it.severity == Severity.CRITICAL || it.severity == Severity.WARN }
        val hasSubjectOrLandscape = s != null || scene == SceneType.LANDSCAPE
        val shootNow = total >= Tuning.READY_SCORE && !blocking && levelOk && steady && hasSubjectOrLandscape

        return Guidance(
            tips = sorted.take(5),
            scores = Scores(exposureScore, sharpScore, compScore, levelScore, lightScore),
            total = total,
            scene = scene,
            target = target,
            suggestedEvStops = suggestedEv,
            shootNow = shootNow
        )
    }

    /**
     * Dónde mover la cámara para llevar el sujeto al punto fuerte.
     * Si el sujeto debe ir a la derecha del cuadro, la cámara se mueve a la izquierda (y viceversa).
     */
    private fun moveMessage(q: PointF, ref: PointF, isFace: Boolean): String {
        val dx = q.x - ref.x
        val dy = q.y - ref.y
        val parts = ArrayList<String>()
        if (abs(dx) > 0.05f) parts.add(if (dx > 0f) "a la izquierda" else "a la derecha")
        if (abs(dy) > 0.05f) parts.add(if (dy > 0f) "hacia arriba" else "hacia abajo")
        val dirs = parts.joinToString(" y ")
        return if (isFace) "Mueve la cámara $dirs: ojos en el tercio superior"
        else "Mueve la cámara $dirs para llevar el sujeto al punto fuerte"
    }
}
