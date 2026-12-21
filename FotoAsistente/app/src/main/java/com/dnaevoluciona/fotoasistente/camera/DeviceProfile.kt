package com.dnaevoluciona.fotoasistente.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import kotlin.math.hypot

/**
 * Informe de diagnóstico: qué expone realmente el teléfono a una app de terceros.
 * Es lo primero que hay que revisar en el HONOR Magic 7 Pro durante la Beta 1
 * (cámaras físicas visibles, rango de zoom, aperturas, nivel de Camera2, RAW, etc.).
 */
object DeviceProfile {

    fun collect(context: Context): String {
        val sb = StringBuilder()
        sb.appendLine("Dispositivo: ${Build.MANUFACTURER} ${Build.MODEL}")
        sb.appendLine("Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        sb.appendLine("SoC: ${if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER + " " + Build.SOC_MODEL else Build.HARDWARE}")
        sb.appendLine("ABI: ${Build.SUPPORTED_ABIS.joinToString()}")
        sb.appendLine("Procesadores lógicos: ${Runtime.getRuntime().availableProcessors()}")
        sb.appendLine()

        val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val ids = try {
            manager.cameraIdList.toList()
        } catch (e: Exception) {
            sb.appendLine("No se pudo listar cámaras: ${e.message}")
            return sb.toString()
        }
        sb.appendLine("Cámaras visibles para apps: ${ids.joinToString()}")
        sb.appendLine()

        for (id in ids) {
            try {
                val c = manager.getCameraCharacteristics(id)
                val facing = when (c.get(CameraCharacteristics.LENS_FACING)) {
                    CameraCharacteristics.LENS_FACING_BACK -> "trasera"
                    CameraCharacteristics.LENS_FACING_FRONT -> "frontal"
                    else -> "externa"
                }
                sb.appendLine("── Cámara $id ($facing)")
                val level = when (c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
                    0 -> "LIMITED"
                    1 -> "FULL"
                    2 -> "LEGACY"
                    3 -> "LEVEL_3"
                    4 -> "EXTERNAL"
                    else -> "?"
                }
                sb.appendLine("Nivel Camera2: $level")

                val phys = c.physicalCameraIds
                if (phys.isNotEmpty()) sb.appendLine("Cámaras físicas internas: ${phys.joinToString()}")

                val size = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)
                val pixels = c.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE)
                if (size != null) sb.appendLine("Sensor: %.2f × %.2f mm".format(size.width, size.height))
                if (pixels != null) {
                    val mp = pixels.width.toLong() * pixels.height / 1_000_000.0
                    sb.appendLine("Matriz: ${pixels.width} × ${pixels.height} (%.1f MP)".format(mp))
                }

                val focals = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
                if (focals != null) {
                    val eq = focals.map { f ->
                        if (size != null) "%.1f mm (≈%.0f mm eq.)".format(f, f * 43.27f / hypot(size.width, size.height))
                        else "%.1f mm".format(f)
                    }
                    sb.appendLine("Focal: ${eq.joinToString()}")
                }
                c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)?.let { ap ->
                    sb.appendLine("Aperturas: ${ap.joinToString { "f/%.1f".format(it) }}")
                }
                c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.let {
                    sb.appendLine("Rango de zoom: %.2f× – %.2f×".format(it.lower, it.upper))
                }
                val step = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)
                val range = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
                if (step != null && range != null) {
                    sb.appendLine("Compensación EV: ${range.lower}..${range.upper} pasos de ${step.numerator}/${step.denominator}")
                }
                val caps = c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.map {
                    when (it) {
                        1 -> "MANUAL_SENSOR"
                        2 -> "MANUAL_POST_PROCESSING"
                        3 -> "RAW"
                        6 -> "BURST_CAPTURE"
                        11 -> "LOGICAL_MULTI_CAMERA"
                        16 -> "ULTRA_HIGH_RESOLUTION"
                        else -> "cap$it"
                    }
                }
                if (!caps.isNullOrEmpty()) sb.appendLine("Capacidades: ${caps.joinToString()}")
                sb.appendLine()
            } catch (e: Exception) {
                sb.appendLine("Cámara $id: sin acceso (${e.javaClass.simpleName})")
                sb.appendLine()
            }
        }
        return sb.toString()
    }
}
