package com.shopbill.erp.ui.design

import com.shopbill.erp.ui.Ui

/**
 * Design tokens for the 13-trade overhaul.
 *
 * One rule governs the whole file: the shopkeeper's chosen theme stays theirs.
 * [Ui.BRAND] and [Ui.SOFT] are whatever accent and tint the shop picked in
 * Settings, so the design layer reads them instead of hard-coding a brand
 * colour. A family accent is a marker, never a replacement: it appears on the
 * family chip and a thin bar, and the primary action keeps the shop's theme.
 *
 * Every number here comes from the design document, section 3. A screen may not
 * invent a value; if something is missing, it belongs in this file first.
 */
object Tokens {

    // ---------------------------------------------------------------- neutrals
    const val INK = 0xFF14201B.toInt()        // all body text; never pure black
    const val MUTED = 0xFF5B6B63.toInt()      // secondary text, captions
    const val LINE = 0xFFCFDBD5.toInt()       // every border, 0.5 dp
    const val SURFACE = 0xFFFFFFFF.toInt()
    const val WARN = 0xFFB4690E.toInt()       // near expiry, credit over limit
    const val DANGER = 0xFFB3261E.toInt()     // expired, negative margin, cash short

    /** The shop's accent, as chosen in Settings. */
    fun brand(): Int = Ui.BRAND

    /** The light tint that goes with it. */
    fun brandTint(): Int = Ui.SOFT

    // ---------------------------------------------------------------- families
    /**
     * A trade family owns one accent. It marks the chip in the header and the
     * bar on the billing screen so a cashier moving between counters always
     * knows which mode they are in. It is never used for money.
     */
    data class Family(val code: String, val label: String, val accent: Int, val tint: Int)

    val F1 = Family("F1", "Loose & Weight", 0xFF14624B.toInt(), 0xFFE8F1ED.toInt())
    val F2 = Family("F2", "Fast Food Counter", 0xFFB4690E.toInt(), 0xFFFDF1E3.toInt())
    val F3 = Family("F3", "Packaged & Batch", 0xFF1F4E79.toInt(), 0xFFE9EFF7.toInt())
    val F4 = Family("F4", "Matrix Fashion", 0xFF5B3E96.toInt(), 0xFFF1ECF9.toInt())
    val F5 = Family("F5", "Wholesale & Distribution", 0xFF3C4A55.toInt(), 0xFFE8EDF1.toInt())

    val FAMILIES = listOf(F1, F2, F3, F4, F5)

    fun family(code: String): Family =
        FAMILIES.firstOrNull { it.code.equals(code, true) } ?: F3

    /**
     * Which family a trade belongs to. The trade name is a label the shopkeeper
     * recognises; the family is what decides the screens.
     */
    fun familyFor(businessType: String): Family {
        val t = businessType.lowercase()
        return when {
            t.contains("grocery") || t.contains("kirana") || t.contains("vegetable") ||
                t.contains("fruit") -> F1
            t.contains("chaat") || t.contains("bakery") || t.contains("sweet") ||
                t.contains("tea") || t.contains("juice") -> F2
            t.contains("apparel") || t.contains("footwear") -> F4
            t.contains("wholesale") || t.contains("godown") || t.contains("distribution") -> F5
            else -> F3
        }
    }

    // ---------------------------------------------------------------- spacing
    // A 4 dp grid. Screen padding 16, gaps 8, card padding 12, row height 56.
    const val S1 = 4
    const val S2 = 8
    const val S3 = 12
    const val S4 = 16
    const val S6 = 24

    const val TOUCH_MIN = 48          // nothing tappable is smaller
    const val TOUCH_PRIMARY = 56      // anything tapped in a queue
    const val APP_BAR_H = 56
    const val ROW_H = 56
    const val TILE_H = 72

    // ---------------------------------------------------------------- type
    const val T_DISPLAY = 26f
    const val T_TITLE = 20f
    const val T_SECTION = 16f
    const val T_BODY = 15f
    const val T_ROW = 14f
    const val T_META = 12f
    const val T_PAD = 34f

    // ---------------------------------------------------------------- shape
    const val R_CARD = 12f
    const val R_INPUT = 8f
    const val R_PILL = 999f

    /** Elevation is zero everywhere; depth comes from a 0.5 dp border. */
    const val BORDER = 0.5f
}
