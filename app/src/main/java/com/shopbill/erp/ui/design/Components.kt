package com.shopbill.erp.ui.design

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The first tranche of the component library: the pieces every screen in the
 * overhaul needs, built on framework views only so they carry no coupling to
 * the existing screens.
 *
 * Each component takes its colours as arguments. That is deliberate: a screen
 * passes the shop's theme for ordinary controls, or a family accent for the
 * family marker, and the component itself never decides.
 */
object Components {

    fun dp(ctx: Context, value: Float): Int =
        (value * ctx.resources.displayMetrics.density + 0.5f).toInt()

    private fun rounded(fill: Int, radiusDp: Float, ctx: Context, borderDp: Float = 0f, borderColor: Int = 0): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(fill)
        d.cornerRadius = dp(ctx, radiusDp).toFloat()
        if (borderDp > 0f) d.setStroke(dp(ctx, borderDp), borderColor)
        return d
    }

    // ---------------------------------------------------------------- text
    fun text(ctx: Context, label: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(ctx).apply {
            text = label
            textSize = sizeSp
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    fun sectionLabel(ctx: Context, label: String): TextView =
        text(ctx, label, Tokens.T_META, Tokens.MUTED, bold = true).apply {
            setPadding(0, dp(ctx, Tokens.S2.toFloat()), 0, dp(ctx, Tokens.S1.toFloat()))
        }

    fun gap(ctx: Context, dpValue: Float): View =
        View(ctx).apply { layoutParams = LinearLayout.LayoutParams(1, dp(ctx, dpValue)) }

    // ---------------------------------------------------------------- surfaces
    fun card(ctx: Context): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, Tokens.S3.toFloat()), dp(ctx, Tokens.S3.toFloat()),
                dp(ctx, Tokens.S3.toFloat()), dp(ctx, Tokens.S3.toFloat()))
            background = rounded(Tokens.SURFACE, Tokens.R_CARD, ctx, Tokens.BORDER, Tokens.LINE)
        }

    fun row(ctx: Context): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

    // ---------------------------------------------------------------- markers
    /** The family chip: colour, code and name. Tapping it opens Family & Features. */
    fun familyChip(ctx: Context, family: Tokens.Family, onClick: (() -> Unit)? = null): TextView =
        text(ctx, family.code + "  " + family.label, Tokens.T_META, 0xFFFFFFFF.toInt(), bold = true).apply {
            setPadding(dp(ctx, Tokens.S2.toFloat()), dp(ctx, 3f), dp(ctx, Tokens.S2.toFloat()), dp(ctx, 3f))
            background = rounded(family.accent, Tokens.R_PILL, ctx)
            if (onClick != null) setOnClickListener { onClick() }
        }

    /** The compact form for the app bar: the family code only, so the title keeps its room. */
    fun familyCodeChip(ctx: Context, family: Tokens.Family, onClick: (() -> Unit)? = null): TextView =
        text(ctx, family.code, Tokens.T_META, 0xFFFFFFFF.toInt(), bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(ctx, Tokens.S2.toFloat()), dp(ctx, 2f), dp(ctx, Tokens.S2.toFloat()), dp(ctx, 2f))
            background = rounded(family.accent, Tokens.R_PILL, ctx)
            if (onClick != null) setOnClickListener { onClick() }
        }

    /**
     * The only place sync state appears. Amber while anything is waiting,
     * grey when the queue is empty. It never blocks billing.
     */
    fun statusChip(ctx: Context, pending: Int, synced: Boolean): TextView {
        val label = when {
            pending > 0 -> "Offline \u00b7 " + pending + " to send"
            synced -> "Synced"
            else -> "Offline"
        }
        val fg = if (pending > 0) Tokens.WARN else Tokens.MUTED
        return text(ctx, label, Tokens.T_META, fg).apply {
            setPadding(dp(ctx, Tokens.S2.toFloat()), dp(ctx, 3f), dp(ctx, Tokens.S2.toFloat()), dp(ctx, 3f))
            background = rounded(Tokens.SURFACE, Tokens.R_PILL, ctx, Tokens.BORDER, Tokens.LINE)
        }
    }

    /** A token number for the food counters: three digits, display size. */
    fun tokenBadge(ctx: Context, token: Int, family: Tokens.Family): TextView =
        text(ctx, String.format("%03d", token), Tokens.T_DISPLAY, family.accent, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(ctx, Tokens.S3.toFloat()), dp(ctx, Tokens.S1.toFloat()),
                dp(ctx, Tokens.S3.toFloat()), dp(ctx, Tokens.S1.toFloat()))
            background = rounded(family.tint, Tokens.R_CARD, ctx)
        }

    // ---------------------------------------------------------------- tiles
    /**
     * A quick key or price tile: name on top, rate or price under it.
     * 72 dp tall so a thumb in a queue cannot miss it.
     */
    fun tile(ctx: Context, name: String, sub: String, accent: Int, onClick: () -> Unit): LinearLayout {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(ctx, Tokens.TILE_H.toFloat())
            setPadding(dp(ctx, Tokens.S2.toFloat()), dp(ctx, Tokens.S1.toFloat()),
                dp(ctx, Tokens.S2.toFloat()), dp(ctx, Tokens.S1.toFloat()))
            background = rounded(Tokens.SURFACE, Tokens.R_INPUT, ctx, Tokens.BORDER, Tokens.LINE)
            isClickable = true
            setOnClickListener { onClick() }
        }
        box.addView(text(ctx, name, Tokens.T_ROW, Tokens.INK, bold = true))
        if (sub.isNotBlank()) box.addView(text(ctx, sub, Tokens.T_META, accent))
        return box
    }

    // ---------------------------------------------------------------- actions
    /**
     * The primary action: full width, 56 dp, the shop's theme colour.
     * A screen has exactly one of these.
     */
    fun primaryButton(ctx: Context, label: String, onClick: () -> Unit): TextView =
        text(ctx, label, Tokens.T_SECTION, 0xFFFFFFFF.toInt(), bold = true).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(ctx, Tokens.TOUCH_PRIMARY.toFloat())
            setPadding(0, dp(ctx, Tokens.S3.toFloat()), 0, dp(ctx, Tokens.S3.toFloat()))
            background = rounded(Tokens.brand(), Tokens.R_INPUT, ctx)
            isClickable = true
            setOnClickListener { onClick() }
        }

    /** A pay button: Cash exact, UPI, Card, Udhaar. Equal weight, 56 dp tall. */
    fun payButton(ctx: Context, label: String, enabled: Boolean = true, onClick: () -> Unit): TextView =
        text(ctx, label, Tokens.T_ROW, 0xFFFFFFFF.toInt(), bold = true).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(ctx, Tokens.TOUCH_PRIMARY.toFloat())
            background = rounded(if (enabled) Tokens.brand() else Tokens.MUTED, Tokens.R_INPUT, ctx)
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.5f
            if (enabled) setOnClickListener { onClick() }
        }

    /** A quiet action: cancel, hold, back. Border only, no fill. */
    fun quietButton(ctx: Context, label: String, onClick: () -> Unit): TextView =
        text(ctx, label, Tokens.T_ROW, Tokens.INK).apply {
            gravity = Gravity.CENTER
            minimumHeight = dp(ctx, Tokens.TOUCH_MIN.toFloat())
            setPadding(dp(ctx, Tokens.S3.toFloat()), dp(ctx, Tokens.S2.toFloat()),
                dp(ctx, Tokens.S3.toFloat()), dp(ctx, Tokens.S2.toFloat()))
            background = rounded(Tokens.SURFACE, Tokens.R_INPUT, ctx, Tokens.BORDER, Tokens.LINE)
            isClickable = true
            setOnClickListener { onClick() }
        }

    // ---------------------------------------------------------------- states
    /**
     * Empty state: one sentence saying what would fill the screen, and the
     * action that starts it. No illustration, no blank screen.
     */
    fun emptyState(ctx: Context, message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null): LinearLayout {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(ctx, Tokens.S4.toFloat()), dp(ctx, Tokens.S6.toFloat()),
                dp(ctx, Tokens.S4.toFloat()), dp(ctx, Tokens.S6.toFloat()))
        }
        box.addView(text(ctx, message, Tokens.T_BODY, Tokens.MUTED))
        if (actionLabel != null && onAction != null) {
            box.addView(gap(ctx, Tokens.S3.toFloat()))
            box.addView(quietButton(ctx, actionLabel, onAction))
        }
        return box
    }
}
