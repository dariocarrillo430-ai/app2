package com.dnaevoluciona.fotoasistente.camera

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import androidx.camera.core.AspectRatio
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.dnaevoluciona.fotoasistente.assistant.Tuning
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Capacidades reales de la cámara enlazada (varían por teléfono; no se asumen). */
class CameraCaps(
    val minZoom: Float,
    val maxZoom: Float,
    val zoom: Float,
    val evMin: Int,
    val evMax: Int,
    val evStep: Float
)

/**
 * Envuelve CameraX: vista previa + análisis + captura, los tres en 4:3 para que
 * el cuadro del análisis, de la vista previa y de la foto coincidan exactamente
 * (así las cajas del asistente caen sobre lo que el usuario ve).
 */
class CameraEngine(
    private val context: Context,
    private val analyzer: ImageAnalysis.Analyzer
) {
    val previewView: PreviewView = PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FILL_CENTER
    }

    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null

    fun bind(owner: LifecycleOwner, onReady: (CameraCaps) -> Unit, onError: (String) -> Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            try {
                val p = future.get()
                provider = p

                val ratio43 = AspectRatioStrategy(
                    AspectRatio.RATIO_4_3,
                    AspectRatioStrategy.FALLBACK_RULE_AUTO
                )

                val preview = Preview.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder().setAspectRatioStrategy(ratio43).build()
                    )
                    .build()
                    .also { it.surfaceProvider = previewView.surfaceProvider }

                // Análisis ligero: 640x480, siempre el último cuadro (descarta los viejos).
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(ratio43)
                            .setResolutionStrategy(
                                ResolutionStrategy(
                                    Size(Tuning.ANALYSIS_WIDTH, Tuning.ANALYSIS_HEIGHT),
                                    ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                                )
                            )
                            .build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                    .build()
                    .also { it.setAnalyzer(analysisExecutor, analyzer) }

                // Captura: máxima calidad y, si el teléfono lo permite, la mayor resolución.
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setAspectRatioStrategy(ratio43)
                            .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                            .setAllowedResolutionMode(ResolutionSelector.PREFER_HIGHER_RESOLUTION_OVER_CAPTURE_RATE)
                            .build()
                    )
                    .build()
                imageCapture = capture

                p.unbindAll()
                val cam = p.bindToLifecycle(
                    owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, capture
                )
                camera = cam

                val zoom = cam.cameraInfo.zoomState.value
                val ev = cam.cameraInfo.exposureState
                onReady(
                    CameraCaps(
                        minZoom = zoom?.minZoomRatio ?: 1f,
                        maxZoom = zoom?.maxZoomRatio ?: 1f,
                        zoom = zoom?.zoomRatio ?: 1f,
                        evMin = ev.exposureCompensationRange.lower,
                        evMax = ev.exposureCompensationRange.upper,
                        evStep = ev.exposureCompensationStep.toFloat()
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo abrir la cámara", e)
                onError("No se pudo abrir la cámara: ${e.message}")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun setZoom(ratio: Float) {
        camera?.cameraControl?.setZoomRatio(ratio)
    }

    fun setEv(index: Int) {
        camera?.cameraControl?.setExposureCompensationIndex(index)
    }

    /** Toque para enfocar y medir la exposición en ese punto (coordenadas de la vista). */
    fun focusAt(x: Float, y: Float) {
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(
            point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        ).setAutoCancelDuration(4, TimeUnit.SECONDS).build()
        camera?.cameraControl?.startFocusAndMetering(action)
    }

    fun takePhoto(onResult: (String) -> Unit) {
        val capture = imageCapture ?: return onResult("La cámara aún no está lista")
        val name = "FA_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/FotoAsistente")
        }
        val options = ImageCapture.OutputFileOptions.Builder(
            context.contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    onResult("Guardada en Imágenes/FotoAsistente")
                }

                override fun onError(exception: ImageCaptureException) {
                    Log.e(TAG, "Error al capturar", exception)
                    onResult("No se pudo guardar: ${exception.message}")
                }
            }
        )
    }

    fun shutdown() {
        provider?.unbindAll()
        analysisExecutor.shutdown()
    }

    private companion object {
        const val TAG = "CameraEngine"
    }
}
