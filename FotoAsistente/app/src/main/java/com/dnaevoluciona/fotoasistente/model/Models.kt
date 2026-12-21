package com.dnaevoluciona.fotoasistente.model

import android.graphics.PointF
import android.graphics.RectF

enum class SceneType(val label: String) {
    AUTO("Auto"),
    PORTRAIT("Retrato"),
    LANDSCAPE("Paisaje"),
    STREET("Calle"),
    DETAIL("Detalle")
}

enum class Severity(val weight: Int) {
    OK(0), INFO(100), WARN(200), CRITICAL(300)
}

enum class SubjectKind(val label: String) {
    FACE("Rostro"),
    OBJECT("Objeto"),
    SALIENT("Zona de interés")
}

/** Consejo mostrado al usuario. [lessonId] enlaza con una lección de [com.dnaevoluciona.fotoasistente.assistant.KnowledgeBase]. */
data class Tip(
    val id: String,
    val severity: Severity,
    val message: String,
    val lessonId: String? = null,
    val priority: Int = 0
) {
    val weight: Int get() = severity.weight + priority
}

/** Métricas de imagen de un cuadro. Todas normalizadas a 0..1 salvo [warmth] (-1 frío .. +1 cálido). */
class Metrics(
    val meanLuma: Float,
    val shadowsClipped: Float,
    val highlightsClipped: Float,
    val contrast: Float,
    val sharpness: Float,
    val warmth: Float,
    val histogram: FloatArray
)

/** Cajas normalizadas (0..1) en el sistema de coordenadas de la vista previa (imagen derecha). */
data class FaceInfo(val box: RectF, val eyesClosed: Boolean, val luma: Float)

data class SubjectInfo(val box: RectF, val kind: SubjectKind, val luma: Float)

class FrameAnalysis(
    val metrics: Metrics,
    val subject: SubjectInfo?,
    val faces: List<FaceInfo>,
    val objects: List<RectF>,
    val horizonY: Float?,
    val horizonStrength: Float,
    val timestampMs: Long
)

data class DeviceMotion(
    val rollDeg: Float = 0f,   // 0 = nivelado. <0: teléfono girado a la derecha (horario); >0: a la izquierda
    val pitchDeg: Float = 0f,  // >0: la cámara apunta hacia abajo
    val gyroRate: Float = 0f,  // rad/s suavizado
    val valid: Boolean = false
)

data class Scores(
    val exposure: Int,
    val sharpness: Int,
    val composition: Int,
    val level: Int,
    val light: Int
)

data class Guidance(
    val tips: List<Tip>,
    val scores: Scores,
    val total: Int,
    val scene: SceneType,
    val target: PointF?,
    val suggestedEvStops: Float,
    val shootNow: Boolean
)
