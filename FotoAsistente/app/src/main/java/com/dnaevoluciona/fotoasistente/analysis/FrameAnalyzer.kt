package com.dnaevoluciona.fotoasistente.analysis

import android.graphics.RectF
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.dnaevoluciona.fotoasistente.assistant.Tuning
import com.dnaevoluciona.fotoasistente.model.FaceInfo
import com.dnaevoluciona.fotoasistente.model.FrameAnalysis
import com.dnaevoluciona.fotoasistente.model.Metrics
import com.dnaevoluciona.fotoasistente.model.SubjectInfo
import com.dnaevoluciona.fotoasistente.model.SubjectKind
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.ln

/**
 * Analizador en tiempo real. Se ejecuta en un hilo propio (ver CameraEngine).
 *
 * Cada cuadro: métricas de imagen (barato, siempre). Cada [Tuning.ML_EVERY_N_FRAMES] cuadros:
 * detección de rostros y objetos con ML Kit (en el dispositivo). Entre detecciones se reutiliza
 * el último resultado hasta [Tuning.ML_STALE_MS].
 */
class FrameAnalyzer : ImageAnalysis.Analyzer {

    private class MlFace(val box: RectF, val eyesClosed: Boolean)

    private val _output = MutableStateFlow<FrameAnalysis?>(null)
    val output: StateFlow<FrameAnalysis?> = _output

    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
    )
    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .build()
    )

    private var frameCounter = 0
    private var lastMlMs = 0L
    private var faces: List<MlFace> = emptyList()
    private var objects: List<RectF> = emptyList()

    override fun analyze(image: ImageProxy) {
        try {
            process(image)
        } catch (t: Throwable) {
            Log.w(TAG, "Fallo analizando cuadro", t)
        } finally {
            image.close()
        }
    }

    private fun process(image: ImageProxy) {
        val rot = image.imageInfo.rotationDegrees
        val now = SystemClock.elapsedRealtime()
        val raw = FrameMath.compute(image, rot)

        if (frameCounter++ % Tuning.ML_EVERY_N_FRAMES == 0) {
            runMl(image, rot, now)
        } else if (now - lastMlMs > Tuning.ML_STALE_MS) {
            faces = emptyList()
            objects = emptyList()
        }

        val faceInfos = faces.map { FaceInfo(it.box, it.eyesClosed, FrameMath.regionLuma(image, it.box, rot)) }
        val subject = pickSubject(image, rot, raw, faceInfos)

        val sharp = (ln(1f + raw.sharpnessVariance) / ln(1f + Tuning.SHARP_REF_VARIANCE)).coerceIn(0f, 1f)
        val metrics = Metrics(
            meanLuma = raw.meanLuma,
            shadowsClipped = raw.shadows,
            highlightsClipped = raw.highlights,
            contrast = raw.contrast,
            sharpness = sharp,
            warmth = raw.warmth,
            histogram = raw.hist64
        )
        _output.value = FrameAnalysis(
            metrics = metrics,
            subject = subject,
            faces = faceInfos,
            objects = objects,
            horizonY = raw.horizonY,
            horizonStrength = raw.horizonStrength,
            timestampMs = now
        )
    }

    private fun pickSubject(
        image: ImageProxy,
        rot: Int,
        raw: RawFrameStats,
        faceInfos: List<FaceInfo>
    ): SubjectInfo? {
        // 1) Rostro más grande
        faceInfos.maxByOrNull { area(it.box) }?.let {
            return SubjectInfo(it.box, SubjectKind.FACE, it.luma)
        }
        // 2) Objeto grande y cercano al centro
        objects.filter { area(it) >= 0.015f }
            .maxByOrNull { area(it) - 0.05f * centerDistance(it) }
            ?.let { box -> return SubjectInfo(box, SubjectKind.OBJECT, FrameMath.regionLuma(image, box, rot)) }
        // 3) Zona más llamativa (saliencia) como respaldo
        val s = raw.saliency
        if (s != null && raw.saliencyStrength > 0.10f) {
            val half = 0.07f
            val box = RectF(s.x - half, s.y - half, s.x + half, s.y + half)
            return SubjectInfo(box, SubjectKind.SALIENT, FrameMath.regionLuma(image, box, rot))
        }
        return null
    }

    private fun runMl(image: ImageProxy, rot: Int, now: Long) {
        val media = image.image ?: return
        val input = InputImage.fromMediaImage(media, rot)
        val uw = if (rot == 90 || rot == 270) image.height else image.width
        val uh = if (rot == 90 || rot == 270) image.width else image.height
        try {
            val detected = Tasks.await(faceDetector.process(input), ML_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            faces = detected.map { f ->
                val left = f.leftEyeOpenProbability
                val right = f.rightEyeOpenProbability
                val closed = left != null && right != null && left < 0.3f && right < 0.3f
                MlFace(normalize(f.boundingBox, uw, uh), closed)
            }
            val objs = Tasks.await(objectDetector.process(input), ML_TIMEOUT_MS, TimeUnit.MILLISECONDS)
            objects = objs.map { normalize(it.boundingBox, uw, uh) }
            lastMlMs = now
        } catch (e: Exception) {
            Log.w(TAG, "ML Kit: ${e.javaClass.simpleName}")
        }
    }

    fun close() {
        faceDetector.close()
        objectDetector.close()
    }

    private fun normalize(r: android.graphics.Rect, w: Int, h: Int) =
        RectF(r.left.toFloat() / w, r.top.toFloat() / h, r.right.toFloat() / w, r.bottom.toFloat() / h)

    private fun area(r: RectF) = r.width() * r.height()
    private fun centerDistance(r: RectF) = abs(r.centerX() - 0.5f) + abs(r.centerY() - 0.5f)

    private companion object {
        const val TAG = "FrameAnalyzer"
        const val ML_TIMEOUT_MS = 400L
    }
}
