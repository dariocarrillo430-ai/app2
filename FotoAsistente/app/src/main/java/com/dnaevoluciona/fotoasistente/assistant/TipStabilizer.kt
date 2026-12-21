package com.dnaevoluciona.fotoasistente.assistant

import com.dnaevoluciona.fotoasistente.model.Tip
import kotlin.math.min

/**
 * Evita el parpadeo de consejos: un consejo aparece solo si se repite [SHOW_AT] evaluaciones seguidas
 * y desaparece con retraso (histéresis), de modo que el texto sea legible.
 */
class TipStabilizer {
    private val score = HashMap<String, Int>()
    private val latest = HashMap<String, Tip>()

    fun update(tips: List<Tip>): List<Tip> {
        val current = tips.associateBy { it.id }
        for ((id, tip) in current) {
            score[id] = min(MAX, (score[id] ?: 0) + 1)
            latest[id] = tip
        }
        val iterator = score.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (!current.containsKey(entry.key)) {
                entry.setValue(entry.value - 1)
                if (entry.value <= 0) {
                    latest.remove(entry.key)
                    iterator.remove()
                }
            }
        }
        return score.filterValues { it >= SHOW_AT }.keys
            .mapNotNull { latest[it] }
            .sortedByDescending { it.weight }
    }

    private companion object {
        const val SHOW_AT = 3
        const val MAX = 8
    }
}
