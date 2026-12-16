package io.github.auborddulit.tasknorris.domain

import kotlin.math.pow

/**
 * Couleurs des listes : la couleur vient d'Agendula ou de Nextcloud et peut manquer
 * de contraste avec le fond (un bleu foncé en thème sombre, un jaune en thème clair).
 * Couleurs en ARGB, sans dépendance à Android.
 */
object ListColors {

    /** Contraste minimal pour un élément graphique (WCAG 2.1, critère 1.4.11). */
    const val MIN_CONTRAST = 3.0

    /**
     * Renvoie [color], éclaircie sur un fond sombre ou assombrie sur un fond clair,
     * juste assez pour atteindre [minContrast] avec [background].
     */
    fun ensureContrast(color: Int, background: Int, minContrast: Double = MIN_CONTRAST): Int {
        val opaque = color or OPAQUE
        if (contrast(opaque, background) >= minContrast) return opaque
        val target = if (luminance(background) < 0.5) WHITE else BLACK
        var amount = 0.0
        var result = opaque
        while (amount < 1.0 && contrast(result, background) < minContrast) {
            amount += 0.05
            result = mix(opaque, target, amount.coerceAtMost(1.0))
        }
        return result
    }

    /** Rapport de contraste WCAG entre deux couleurs opaques, de 1 à 21. */
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a) + 0.05
        val lb = luminance(b) + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }

    /** Luminance relative WCAG, de 0 (noir) à 1 (blanc). */
    fun luminance(color: Int): Double {
        fun channel(shift: Int): Double {
            val c = ((color shr shift) and 0xFF) / 255.0
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
    }

    private fun mix(from: Int, to: Int, amount: Double): Int {
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * amount).toInt().coerceIn(0, 255)
        }
        return OPAQUE or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private const val OPAQUE = 0xFF shl 24
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
}
