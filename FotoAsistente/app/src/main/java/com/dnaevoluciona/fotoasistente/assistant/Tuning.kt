package com.dnaevoluciona.fotoasistente.assistant

/**
 * Todos los umbrales del asistente en un solo lugar.
 * Son valores iniciales (ver documento de conocimiento, sección 7) y están pensados
 * para calibrarse con pruebas reales en el HONOR Magic 7 Pro.
 */
object Tuning {
    // Nivel / horizonte (grados)
    const val LEVEL_OK_DEG = 1.0f
    const val LEVEL_WARN_DEG = 2.5f
    const val LEVEL_CRITICAL_DEG = 6.0f

    // Exposición (fracciones 0..1 de píxeles / luma media)
    const val HIGHLIGHT_WARN = 0.04f
    const val HIGHLIGHT_CRITICAL = 0.12f
    const val SHADOW_WARN = 0.30f
    const val DARK_MEAN = 0.22f
    const val BRIGHT_MEAN = 0.72f
    const val CONTRAST_LOW = 0.28f

    // Nitidez y estabilidad
    const val SHARP_REF_VARIANCE = 1200f   // varianza del Laplaciano que equivale a "muy nítido"
    const val SHARP_WARN = 0.38f           // nitidez normalizada por debajo de la cual se avisa
    const val GYRO_STEADY = 0.12f          // rad/s
    const val GYRO_SHAKY = 0.45f           // rad/s

    // Composición
    const val POWER_POINT_NEAR = 0.09f     // distancia normalizada a un punto fuerte
    const val HORIZON_CENTER_BAND = 0.06f
    const val HORIZON_MIN_STRENGTH = 0.12f // diferencia de brillo mínima para considerar un horizonte
    const val FACE_SMALL_AREA = 0.02f
    const val SUBJECT_SMALL_AREA = 0.03f
    const val EDGE_MARGIN = 0.015f
    const val EYE_LINE_FRACTION = 0.40f    // los ojos están ~40% hacia abajo desde el tope de la caja del rostro
    const val DIGITAL_ZOOM_FROM = 3.2f

    // Disparo sugerido
    const val READY_SCORE = 82
    const val READY_STABLE_STEPS = 5       // evaluaciones consecutivas (~0,5 s)

    // Rendimiento
    const val ANALYSIS_WIDTH = 640
    const val ANALYSIS_HEIGHT = 480
    const val ML_EVERY_N_FRAMES = 3
    const val ML_STALE_MS = 700L
    const val UI_INTERVAL_MS = 100L
    const val EMA_ALPHA = 0.35f
}
