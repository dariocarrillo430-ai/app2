package com.dnaevoluciona.fotoasistente.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dnaevoluciona.fotoasistente.analysis.FrameAnalyzer
import com.dnaevoluciona.fotoasistente.analysis.MotionSensor
import com.dnaevoluciona.fotoasistente.assistant.GuidanceEngine
import com.dnaevoluciona.fotoasistente.assistant.GuidanceInput
import com.dnaevoluciona.fotoasistente.assistant.TipStabilizer
import com.dnaevoluciona.fotoasistente.assistant.Tuning
import com.dnaevoluciona.fotoasistente.camera.CameraCaps
import com.dnaevoluciona.fotoasistente.model.DeviceMotion
import com.dnaevoluciona.fotoasistente.model.FrameAnalysis
import com.dnaevoluciona.fotoasistente.model.Guidance
import com.dnaevoluciona.fotoasistente.model.Metrics
import com.dnaevoluciona.fotoasistente.model.SceneType
import com.dnaevoluciona.fotoasistente.model.Tip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class Screen { CAMERA, LESSONS, DIAGNOSTICS }

data class UiState(
    val guidance: Guidance? = null,
    val tips: List<Tip> = emptyList(),
    val analysis: FrameAnalysis? = null,
    val motion: DeviceMotion = DeviceMotion(),
    val mode: SceneType = SceneType.AUTO,
    val scene: SceneType = SceneType.LANDSCAPE,
    val ready: Boolean = false,
    val showGrid: Boolean = true,
    val screen: Screen = Screen.CAMERA,
    val lessonFocus: String? = null,
    val zoom: Float = 1f,
    val zoomMin: Float = 1f,
    val zoomMax: Float = 1f,
    val lenses: List<Float> = listOf(1f),
    val evIndex: Int = 0,
    val evMin: Int = 0,
    val evMax: Int = 0,
    val evStep: Float = 0f,
    val evSuggestion: Int = 0,
    val toast: String? = null
)

/**
 * Une analizador de imagen + sensores + motor de reglas.
 * El análisis llega a ~30 fps; la interfaz se actualiza a ~10 Hz con métricas suavizadas.
 */
class AssistantViewModel(app: Application) : AndroidViewModel(app) {

    val analyzer = FrameAnalyzer()
    val motion = MotionSensor(app)

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val stabilizer = TipStabilizer()
    private var smoothed: Metrics? = null
    private var lastEmitMs = 0L
    private var readySteps = 0
    private var stableScene = SceneType.LANDSCAPE
    private var sceneCandidate = SceneType.LANDSCAPE
    private var sceneVotes = 0

    init {
        viewModelScope.launch(Dispatchers.Default) {
            analyzer.output.filterNotNull().collect { onFrame(it) }
        }
    }

    private fun onFrame(a: FrameAnalysis) {
        val m = smooth(a.metrics)
        if (a.timestampMs - lastEmitMs < Tuning.UI_INTERVAL_MS) return
        lastEmitMs = a.timestampMs

        val state = _ui.value
        val scene = resolveScene(state.mode, a)
        val guidance = GuidanceEngine.evaluate(
            GuidanceInput(a, m, motion.state.value, scene, state.zoom)
        )
        val tips = stabilizer.update(guidance.tips)

        readySteps = if (guidance.shootNow) readySteps + 1 else 0
        val ready = readySteps >= Tuning.READY_STABLE_STEPS

        val evDelta = if (state.evStep > 0f && guidance.suggestedEvStops != 0f)
            (guidance.suggestedEvStops / state.evStep).roundToInt() else 0

        _ui.update {
            it.copy(
                guidance = guidance,
                tips = tips,
                analysis = a,
                motion = motion.state.value,
                scene = scene,
                ready = ready,
                evSuggestion = evDelta
            )
        }
    }

    /** Escena automática con histéresis: cambia solo tras ~0,6 s de votos consecutivos. */
    private fun resolveScene(mode: SceneType, a: FrameAnalysis): SceneType {
        if (mode != SceneType.AUTO) return mode
        val detected = GuidanceEngine.detectScene(a)
        if (detected == stableScene) {
            sceneVotes = 0
        } else if (detected == sceneCandidate) {
            if (++sceneVotes >= 6) {
                stableScene = detected
                sceneVotes = 0
            }
        } else {
            sceneCandidate = detected
            sceneVotes = 1
        }
        return stableScene
    }

    private fun smooth(cur: Metrics): Metrics {
        val p = smoothed
        if (p == null) {
            smoothed = cur
            return cur
        }
        val k = Tuning.EMA_ALPHA
        fun e(old: Float, new: Float) = old + k * (new - old)
        val s = Metrics(
            meanLuma = e(p.meanLuma, cur.meanLuma),
            shadowsClipped = e(p.shadowsClipped, cur.shadowsClipped),
            highlightsClipped = e(p.highlightsClipped, cur.highlightsClipped),
            contrast = e(p.contrast, cur.contrast),
            sharpness = e(p.sharpness, cur.sharpness),
            warmth = e(p.warmth, cur.warmth),
            histogram = cur.histogram
        )
        smoothed = s
        return s
    }

    // ------------------------------------------------------------ acciones de la UI

    fun onCameraReady(caps: CameraCaps) {
        val candidates = listOf(0.5f, 1f, 2f, 3f, 5f, 10f)
        val lenses = candidates.filter { it >= caps.minZoom - 0.01f && it <= caps.maxZoom + 0.01f }
            .ifEmpty { listOf(caps.zoom) }
        _ui.update {
            it.copy(
                zoom = caps.zoom, zoomMin = caps.minZoom, zoomMax = caps.maxZoom, lenses = lenses,
                evMin = caps.evMin, evMax = caps.evMax, evStep = caps.evStep, evIndex = 0
            )
        }
    }

    fun setMode(mode: SceneType) = _ui.update { it.copy(mode = mode) }
    fun toggleGrid() = _ui.update { it.copy(showGrid = !it.showGrid) }
    fun setZoom(z: Float) = _ui.update { it.copy(zoom = z) }
    fun setEv(index: Int) = _ui.update { it.copy(evIndex = index) }
    fun setScreen(screen: Screen, lesson: String? = null) =
        _ui.update { it.copy(screen = screen, lessonFocus = lesson) }

    fun showToast(msg: String) = _ui.update { it.copy(toast = msg) }
    fun clearToast() = _ui.update { it.copy(toast = null) }

    override fun onCleared() {
        motion.stop()
        analyzer.close()
        super.onCleared()
    }
}
