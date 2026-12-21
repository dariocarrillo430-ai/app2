package com.dnaevoluciona.fotoasistente.analysis

import android.graphics.PointF
import android.graphics.RectF
import androidx.camera.core.ImageProxy
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Estadísticas crudas de un cuadro YUV_420_888. Las coordenadas ya están en orientación "derecha" (upright). */
class RawFrameStats(
    val meanLuma: Float,
    val shadows: Float,
    val highlights: Float,
    val contrast: Float,
    val sharpnessVariance: Float,
    val warmth: Float,
    val hist64: FloatArray,
    val saliency: PointF?,
    val saliencyStrength: Float,
    val horizonY: Float?,
    val horizonStrength: Float
)

/**
 * Matemática de imagen pura y barata (CPU, sin asignaciones por píxel).
 * Muestrea el plano Y cada [STEP] píxeles: a 640x480 son ~19 mil muestras por cuadro,
 * suficiente para histograma, nitidez y saliencia sin calentar el teléfono.
 */
object FrameMath {
    private const val STEP = 4
    private const val GW = 16
    private const val GH = 12

    fun compute(img: ImageProxy, rot: Int): RawFrameStats {
        val w = img.width
        val h = img.height
        val plane = img.planes[0]
        val buf = plane.buffer
        val rs = plane.rowStride
        val ps = plane.pixelStride

        val hist = IntArray(256)
        var n = 0
        var lapN = 0
        var lapSum = 0.0
        var lapSq = 0.0
        val cellSum = FloatArray(GW * GH)
        val cellSq = FloatArray(GW * GH)
        val cellN = IntArray(GW * GH)
        val colSum = FloatArray(w / STEP + 1)
        val colN = IntArray(w / STEP + 1)
        val rowSum = FloatArray(h / STEP + 1)
        val rowN = IntArray(h / STEP + 1)

        var y = STEP
        while (y < h - STEP) {
            val base = y * rs
            val up = (y - 1) * rs
            val dn = (y + 1) * rs
            var x = STEP
            while (x < w - STEP) {
                val c = buf.get(base + x * ps).toInt() and 0xFF
                val l = buf.get(base + (x - 1) * ps).toInt() and 0xFF
                val r = buf.get(base + (x + 1) * ps).toInt() and 0xFF
                val u = buf.get(up + x * ps).toInt() and 0xFF
                val d = buf.get(dn + x * ps).toInt() and 0xFF

                hist[c]++
                n++

                val lap = (4 * c - l - r - u - d).toDouble()
                lapSum += lap
                lapSq += lap * lap
                lapN++

                val cell = (y * GH / h) * GW + (x * GW / w)
                cellSum[cell] += c.toFloat()
                cellSq[cell] += c.toFloat() * c
                cellN[cell]++

                colSum[x / STEP] += c.toFloat()
                colN[x / STEP]++
                rowSum[y / STEP] += c.toFloat()
                rowN[y / STEP]++

                x += STEP
            }
            y += STEP
        }
        if (n == 0) return emptyStats()

        // ---- Histograma y percentiles
        var sum = 0L
        for (i in 0..255) sum += hist[i].toLong() * i
        val mean = sum.toFloat() / n
        var shadows = 0
        for (i in 0..8) shadows += hist[i]
        var highlights = 0
        for (i in 247..255) highlights += hist[i]
        val p5 = percentile(hist, n, 0.05f)
        val p95 = percentile(hist, n, 0.95f)
        val hist64 = FloatArray(64)
        for (i in 0..255) hist64[i shr 2] += hist[i].toFloat() / n

        // ---- Nitidez (varianza del Laplaciano)
        val lapMean = lapSum / lapN
        val lapVar = (lapSq / lapN - lapMean * lapMean).coerceAtLeast(0.0).toFloat()

        // ---- Tono dominante cálido/frío (a partir de U y V)
        val warmth = chromaWarmth(img)

        // ---- Saliencia: centro de masa de contraste local + diferencia con la media global
        val sal = FloatArray(GW * GH)
        var salMean = 0f
        var salMax = 0f
        for (i in sal.indices) {
            if (cellN[i] == 0) continue
            val m = cellSum[i] / cellN[i]
            val variance = (cellSq[i] / cellN[i] - m * m).coerceAtLeast(0f)
            val s = abs(m - mean) * 0.6f + sqrt(variance) * 0.4f
            sal[i] = s
            salMean += s
            if (s > salMax) salMax = s
        }
        salMean /= sal.size
        var wsum = 0f
        var cx = 0f
        var cy = 0f
        for (gy in 0 until GH) {
            for (gx in 0 until GW) {
                val wgt = (sal[gy * GW + gx] - salMean).coerceAtLeast(0f)
                val w2 = wgt * wgt
                wsum += w2
                cx += w2 * (gx + 0.5f) / GW
                cy += w2 * (gy + 0.5f) / GH
            }
        }
        val saliency = if (wsum > 0f) rotateNorm(cx / wsum, cy / wsum, rot) else null

        // ---- Horizonte: mayor transición de brillo a lo largo del eje vertical "derecho"
        val vertical = if (rot == 90 || rot == 270) meanProfile(colSum, colN) else meanProfile(rowSum, rowN)
        val profile = if (rot == 270 || rot == 180) vertical.reversedArray() else vertical
        val horizon = findHorizon(profile)

        return RawFrameStats(
            meanLuma = mean / 255f,
            shadows = shadows.toFloat() / n,
            highlights = highlights.toFloat() / n,
            contrast = (p95 - p5) / 255f,
            sharpnessVariance = lapVar,
            warmth = warmth,
            hist64 = hist64,
            saliency = saliency,
            saliencyStrength = salMax / 255f,
            horizonY = horizon?.first,
            horizonStrength = horizon?.second ?: 0f
        )
    }

    /** Luma media (0..1) dentro de una caja normalizada en orientación derecha. */
    fun regionLuma(img: ImageProxy, box: RectF, rot: Int): Float {
        val a = uprightToSensor(box.left.coerceIn(0f, 1f), box.top.coerceIn(0f, 1f), rot)
        val b = uprightToSensor(box.right.coerceIn(0f, 1f), box.bottom.coerceIn(0f, 1f), rot)
        val w = img.width
        val h = img.height
        val x0 = (min(a.x, b.x) * w).toInt().coerceIn(0, w - 1)
        val x1 = (max(a.x, b.x) * w).toInt().coerceIn(0, w - 1)
        val y0 = (min(a.y, b.y) * h).toInt().coerceIn(0, h - 1)
        val y1 = (max(a.y, b.y) * h).toInt().coerceIn(0, h - 1)
        if (x1 <= x0 || y1 <= y0) return 0f
        val plane = img.planes[0]
        val buf = plane.buffer
        val step = max(1, min(x1 - x0, y1 - y0) / 12)
        var sum = 0L
        var n = 0
        var y = y0
        while (y <= y1) {
            var x = x0
            while (x <= x1) {
                sum += buf.get(y * plane.rowStride + x * plane.pixelStride).toInt() and 0xFF
                n++
                x += step
            }
            y += step
        }
        return if (n == 0) 0f else sum.toFloat() / n / 255f
    }

    // ---------------------------------------------------------------- helpers

    private fun emptyStats() = RawFrameStats(0.5f, 0f, 0f, 0.5f, 0f, 0f, FloatArray(64), null, 0f, null, 0f)

    private fun percentile(hist: IntArray, n: Int, p: Float): Float {
        val target = n * p
        var acc = 0
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= target) return i.toFloat()
        }
        return 255f
    }

    private fun chromaWarmth(img: ImageProxy): Float {
        val up = img.planes[1]
        val vp = img.planes[2]
        val ub = up.buffer
        val vb = vp.buffer
        val cw = img.width / 2
        val ch = img.height / 2
        var uSum = 0L
        var vSum = 0L
        var n = 0
        var cy = 2
        while (cy < ch) {
            var cx = 2
            while (cx < cw) {
                val ui = cy * up.rowStride + cx * up.pixelStride
                val vi = cy * vp.rowStride + cx * vp.pixelStride
                if (ui < ub.limit() && vi < vb.limit()) {
                    uSum += ub.get(ui).toInt() and 0xFF
                    vSum += vb.get(vi).toInt() and 0xFF
                    n++
                }
                cx += 4
            }
            cy += 4
        }
        if (n == 0) return 0f
        val mu = uSum.toFloat() / n - 128f   // + = azul
        val mv = vSum.toFloat() / n - 128f   // + = rojo
        return ((mv - mu) / 40f).coerceIn(-1f, 1f)
    }

    private fun meanProfile(sum: FloatArray, count: IntArray): FloatArray {
        val out = ArrayList<Float>(sum.size)
        for (i in sum.indices) if (count[i] > 0) out.add(sum[i] / count[i])
        return out.toFloatArray()
    }

    /** Devuelve (posición vertical normalizada, intensidad 0..1) de la mayor transición de brillo. */
    private fun findHorizon(p: FloatArray): Pair<Float, Float>? {
        val len = p.size
        if (len < 20) return null
        val s = FloatArray(len) { i ->
            (p[max(0, i - 1)] + p[i] + p[min(len - 1, i + 1)]) / 3f
        }
        val k = max(3, (len * 0.06f).toInt())
        var best = 0f
        var bestIdx = -1
        val from = (len * 0.15f).toInt()
        val to = (len * 0.85f).toInt()
        for (i in from..to) {
            if (i - k < 0 || i + k >= len) continue
            val d = abs(s[i + k] - s[i - k])
            if (d > best) {
                best = d
                bestIdx = i
            }
        }
        if (bestIdx < 0) return null
        return Pair(bestIdx.toFloat() / len, best / 255f)
    }

    /** Sensor -> orientación derecha. rot = rotationDegrees de ImageProxy (giro horario necesario). */
    fun rotateNorm(x: Float, y: Float, rot: Int): PointF = when (rot) {
        90 -> PointF(1f - y, x)
        180 -> PointF(1f - x, 1f - y)
        270 -> PointF(y, 1f - x)
        else -> PointF(x, y)
    }

    /** Orientación derecha -> sensor (inversa de [rotateNorm]). */
    fun uprightToSensor(u: Float, v: Float, rot: Int): PointF = when (rot) {
        90 -> PointF(v, 1f - u)
        180 -> PointF(1f - u, 1f - v)
        270 -> PointF(1f - v, u)
        else -> PointF(u, v)
    }
}
