package com.dnaevoluciona.fotoasistente.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dnaevoluciona.fotoasistente.camera.CameraEngine
import com.dnaevoluciona.fotoasistente.model.SceneType
import com.dnaevoluciona.fotoasistente.model.Severity
import kotlinx.coroutines.delay
import kotlin.math.abs

private val PanelBg = Color(0xFF16181D)

@Composable
fun CameraScreen(vm: AssistantViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val engine = remember { CameraEngine(context, vm.analyzer) }
    val haptics = LocalHapticFeedback.current

    DisposableEffect(lifecycleOwner) {
        engine.bind(lifecycleOwner, onReady = vm::onCameraReady, onError = vm::showToast)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> vm.motion.start()
                Lifecycle.Event.ON_PAUSE -> vm.motion.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vm.motion.stop()
            engine.shutdown()
        }
    }

    // Vibración corta al llegar el momento de disparar.
    LaunchedEffect(ui.ready) {
        if (ui.ready) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    LaunchedEffect(ui.toast) {
        if (ui.toast != null) {
            delay(2500)
            vm.clearToast()
        }
    }
    BackHandler(enabled = ui.screen != Screen.CAMERA) { vm.setScreen(Screen.CAMERA) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // La cámara permanece compuesta siempre (la PreviewView no se puede re-adjuntar a otro padre).
        CameraContent(ui, vm, engine)

        when (ui.screen) {
            Screen.LESSONS -> LessonsScreen(ui.lessonFocus) { vm.setScreen(Screen.CAMERA) }
            Screen.DIAGNOSTICS -> DiagnosticsScreen { vm.setScreen(Screen.CAMERA) }
            Screen.CAMERA -> Unit
        }

        ui.toast?.let {
            Text(
                it,
                color = Color.White,
                fontSize = 14.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC000000), RoundedCornerShape(12.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun CameraContent(ui: UiState, vm: AssistantViewModel, engine: CameraEngine) {
    val zoomNow = rememberUpdatedState(ui.zoom)
    val zoomRange = rememberUpdatedState(ui.zoomMin to ui.zoomMax)

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        // ------------------------------------------------ vista previa 4:3 con overlay
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp))
        ) {
            AndroidView(factory = { engine.previewView }, modifier = Modifier.fillMaxSize())

            GuidanceOverlay(
                ui = ui,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) { detectTapGestures { engine.focusAt(it.x, it.y) } }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            val (lo, hi) = zoomRange.value
                            val z = (zoomNow.value * zoomChange).coerceIn(lo, hi)
                            if (abs(z - zoomNow.value) > 0.005f) {
                                engine.setZoom(z)
                                vm.setZoom(z)
                            }
                        }
                    }
            )

            // Puntuación (arriba izquierda)
            ScoreBadge(ui, Modifier.align(Alignment.TopStart).padding(12.dp))

            // ¡AHORA! (arriba centro)
            if (ui.ready) {
                Text(
                    "¡AHORA!",
                    color = Color.Black,
                    fontWeight = FontWeight.Black,
                    fontSize = 16.sp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 16.dp)
                        .background(ColorGood, RoundedCornerShape(50))
                        .padding(horizontal = 18.dp, vertical = 6.dp)
                )
            }

            // Menú (arriba derecha)
            Column(
                Modifier.align(Alignment.TopEnd).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                Pill(if (ui.showGrid) "Cuadrícula ✓" else "Cuadrícula") { vm.toggleGrid() }
                Pill("Aprende") { vm.setScreen(Screen.LESSONS) }
                Pill("Info") { vm.setScreen(Screen.DIAGNOSTICS) }
            }

            // Histograma (abajo izquierda)
            Histogram(
                ui.analysis?.metrics?.histogram,
                Modifier.align(Alignment.BottomStart).padding(12.dp).size(96.dp, 44.dp)
            )

            // EV sugerido / actual (abajo derecha)
            Column(
                Modifier.align(Alignment.BottomEnd).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.End
            ) {
                if (ui.evSuggestion != 0 && ui.evStep > 0f) {
                    val stops = ui.evSuggestion * ui.evStep
                    Pill("Aplicar EV ${signed(stops)}", highlight = true) {
                        val idx = (ui.evIndex + ui.evSuggestion).coerceIn(ui.evMin, ui.evMax)
                        engine.setEv(idx)
                        vm.setEv(idx)
                    }
                }
                if (ui.evIndex != 0 && ui.evStep > 0f) {
                    Pill("EV ${signed(ui.evIndex * ui.evStep)} · reiniciar") {
                        engine.setEv(0)
                        vm.setEv(0)
                    }
                }
            }
        }

        // ------------------------------------------------ panel inferior
        Column(
            Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CoachCard(ui, onWhy = { id -> vm.setScreen(Screen.LESSONS, id) })

            // Lentes
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ui.lenses.forEach { r ->
                    val selected = abs(ui.zoom - r) < 0.15f
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (selected) Color.White else Color(0xFF2A2D35))
                            .clickable {
                                engine.setZoom(r)
                                vm.setZoom(r)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            lensLabel(r),
                            color = if (selected) Color.Black else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            // Modos de escena
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                SceneType.values().forEach { mode ->
                    val label = if (mode == SceneType.AUTO && ui.mode == SceneType.AUTO) "Auto · ${ui.scene.label}"
                    else mode.label
                    Pill(label, highlight = ui.mode == mode) { vm.setMode(mode) }
                }
            }

            // Obturador
            Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.Center) {
                val ring = if (ui.ready) ColorGood else Color.White
                Box(
                    Modifier
                        .size(76.dp)
                        .border(4.dp, ring, CircleShape)
                        .padding(7.dp)
                        .clip(CircleShape)
                        .background(if (ui.ready) ColorGood else Color.White)
                        .clickable {
                            engine.takePhoto { msg ->
                                val score = ui.guidance?.total
                                vm.showToast(if (score != null) "$msg · puntuación $score" else msg)
                            }
                        }
                )
            }
        }
    }
}

@Composable
private fun ScoreBadge(ui: UiState, modifier: Modifier) {
    val total = ui.guidance?.total
    val color = when {
        total == null -> Color.Gray
        total >= 80 -> ColorGood
        total >= 55 -> ColorWarn
        else -> ColorCrit
    }
    Box(
        modifier
            .size(50.dp)
            .background(color.copy(alpha = 0.92f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            total?.toString() ?: "–",
            color = Color.Black,
            fontWeight = FontWeight.Black,
            fontSize = 20.sp
        )
    }
}

@Composable
private fun CoachCard(ui: UiState, onWhy: (String) -> Unit) {
    val primary = ui.tips.firstOrNull()
    val secondary = ui.tips.drop(1).take(2)
    Column(
        Modifier
            .fillMaxWidth()
            .background(PanelBg, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (primary == null) {
            Text(
                if (ui.analysis == null) "Analizando la escena…" else "Encuadra tu sujeto: te iré guiando.",
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
        } else {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = 6.dp, end = 10.dp)
                        .size(10.dp)
                        .background(severityColor(primary.severity), CircleShape)
                )
                Text(
                    primary.message,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
            }
            primary.lessonId?.let { id ->
                Text(
                    "¿Por qué?",
                    color = ColorInfo,
                    fontSize = 13.sp,
                    modifier = Modifier.clickable { onWhy(id) }
                )
            }
        }
        secondary.forEach { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .padding(end = 8.dp)
                        .size(7.dp)
                        .background(severityColor(t.severity), CircleShape)
                )
                Text(t.message, color = Color(0xFFB8BCC6), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun Histogram(bins: FloatArray?, modifier: Modifier) {
    Canvas(modifier.background(Color(0x66000000), RoundedCornerShape(6.dp)).padding(4.dp)) {
        if (bins == null || bins.isEmpty()) return@Canvas
        val peak = (bins.maxOrNull() ?: 0f).coerceAtLeast(0.001f)
        val bw = size.width / bins.size
        for (i in bins.indices) {
            val bh = size.height * (bins[i] / peak).coerceIn(0f, 1f)
            drawRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(i * bw, size.height - bh),
                size = androidx.compose.ui.geometry.Size(bw * 0.9f, bh)
            )
        }
    }
}

@Composable
fun Pill(text: String, highlight: Boolean = false, onClick: () -> Unit) {
    Text(
        text,
        color = if (highlight) Color.Black else Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (highlight) Color.White else Color(0xB3000000))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

private fun lensLabel(r: Float): String =
    if (r % 1f == 0f) "${r.toInt()}×" else "${"%.1f".format(r).replace('.', ',')}×"

private fun signed(v: Float): String {
    val s = "%.1f".format(abs(v)).replace('.', ',')
    return if (v >= 0f) "+$s" else "−$s"
}
