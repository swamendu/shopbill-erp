package com.shopbill.erp.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast

object Ui {
    // ---- palette: all of these change with the chosen theme / night mode ----
    var INK = 0xFF111111.toInt()
    var MUTED = 0xFF6B6B6B.toInt()
    var LINE = 0xFFDDDDD8.toInt()
    var PAPER = 0xFFF7F7F5.toInt()
    var WHITE = 0xFFFFFFFF.toInt()
    var BRAND = 0xFF0B5D3B.toInt()
    var BRAND_DARK = 0xFF084029.toInt()
    var SOFT = 0xFFEAF3EE.toInt()
    const val DANGER = 0xFFB3261E.toInt()

    /** name, brand colour, soft tint */
    val THEMES = listOf(
        Triple("Green", 0xFF0B5D3B.toInt(), 0xFFEAF3EE.toInt()),
        Triple("Blue", 0xFF1B4F8A.toInt(), 0xFFE8F0FA.toInt()),
        Triple("Maroon", 0xFF8A1B2E.toInt(), 0xFFFAEAEC.toInt()),
        Triple("Purple", 0xFF5B2D8E.toInt(), 0xFFF1EAF9.toInt()),
        Triple("Teal", 0xFF0F6E6E.toInt(), 0xFFE6F4F4.toInt()),
        Triple("Orange", 0xFFB35A00.toInt(), 0xFFFDF0E3.toInt()),
        Triple("Indigo", 0xFF2C3E8F.toInt(), 0xFFE9ECF9.toInt()),
        Triple("Charcoal", 0xFF2F2F33.toInt(), 0xFFEDEDEF.toInt())
    )

    var themeName = "Green"
    var night = false

    /** Applies the saved theme and night mode. Called before any screen is drawn. */
    fun apply(theme: String, nightMode: Boolean) {
        themeName = theme
        night = nightMode
        val t = THEMES.firstOrNull { it.first == theme } ?: THEMES[0]
        BRAND = if (night) lighten(t.second) else t.second
        BRAND_DARK = if (night) darken(t.second) else darken(t.second)
        if (night) {
            INK = 0xFFEDEDEE.toInt()
            MUTED = 0xFF9C9CA0.toInt()
            LINE = 0xFF3A3A3E.toInt()
            PAPER = 0xFF111113.toInt()
            WHITE = 0xFF1D1D20.toInt()
            SOFT = blend(t.second, 0xFF1D1D20.toInt())
        } else {
            INK = 0xFF111111.toInt()
            MUTED = 0xFF6B6B6B.toInt()
            LINE = 0xFFDDDDD8.toInt()
            PAPER = 0xFFF7F7F5.toInt()
            WHITE = 0xFFFFFFFF.toInt()
            SOFT = t.third
        }
    }

    private fun darken(c: Int): Int {
        val r = ((c shr 16) and 0xFF) * 70 / 100
        val g = ((c shr 8) and 0xFF) * 70 / 100
        val b = (c and 0xFF) * 70 / 100
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun lighten(c: Int): Int {
        val r = (((c shr 16) and 0xFF) + (255 - ((c shr 16) and 0xFF)) * 35 / 100)
        val g = (((c shr 8) and 0xFF) + (255 - ((c shr 8) and 0xFF)) * 35 / 100)
        val b = ((c and 0xFF) + (255 - (c and 0xFF)) * 35 / 100)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** mix the brand colour into the card colour so tints stay dark in night mode */
    private fun blend(brand: Int, base: Int): Int {
        val br = (brand shr 16) and 0xFF; val bg = (brand shr 8) and 0xFF; val bb = brand and 0xFF
        val cr = (base shr 16) and 0xFF; val cg = (base shr 8) and 0xFF; val cb = base and 0xFF
        val r = (cr * 78 + br * 22) / 100
        val g = (cg * 78 + bg * 22) / 100
        val b = (cb * 78 + bb * 22) / 100
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun dp(c: Context, v: Float): Int = (v * c.resources.displayMetrics.density).toInt()

    fun num(s: String?): Double = s?.trim()?.toDoubleOrNull() ?: 0.0

    fun rounded(color: Int, radius: Float, c: Context, stroke: Int = 0, strokeColor: Int = LINE): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(c, radius).toFloat()
            if (stroke > 0) setStroke(dp(c, stroke.toFloat()), strokeColor)
        }

    fun tv(c: Context, text: String, size: Float = 14f, color: Int = INK, bold: Boolean = false): TextView =
        TextView(c).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }

    fun et(c: Context, hint: String, value: String = "", numeric: Boolean = false, decimal: Boolean = false, multiline: Boolean = false): EditText =
        EditText(c).apply {
            this.hint = hint
            setText(value)
            textSize = 15f
            setTextColor(INK)
            setHintTextColor(0xFF9E9E9E.toInt())
            setSingleLine(!multiline)
            if (multiline) { minLines = 2; gravity = Gravity.TOP }
            inputType = when {
                decimal -> InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
                numeric -> InputType.TYPE_CLASS_NUMBER
                multiline -> InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                else -> InputType.TYPE_CLASS_TEXT
            }
            setPadding(dp(c, 12f), dp(c, 10f), dp(c, 12f), dp(c, 10f))
            background = rounded(WHITE, 8f, c, 1, LINE)
        }

    fun btn(c: Context, text: String, primary: Boolean = true): Button =
        Button(c).apply {
            this.text = text
            textSize = 14f
            isAllCaps = false
            setTextColor(if (primary) WHITE else BRAND)
            background = rounded(if (primary) BRAND else SOFT, 10f, c, if (primary) 0 else 1, if (primary) BRAND else SOFT)
            setPadding(dp(c, 16f), dp(c, 10f), dp(c, 16f), dp(c, 10f))
            minHeight = dp(c, 46f)
        }

    private class InkAdapter(c: Context, items: List<String>) :
        ArrayAdapter<String>(c, android.R.layout.simple_spinner_item, items) {
        override fun getView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
            val v = super.getView(position, convertView, parent) as TextView
            v.setTextColor(INK)
            v.textSize = 15f
            return v
        }
        override fun getDropDownView(position: Int, convertView: View?, parent: android.view.ViewGroup): View {
            val v = super.getDropDownView(position, convertView, parent) as TextView
            v.setTextColor(INK)
            v.setBackgroundColor(WHITE)
            v.textSize = 15f
            v.setPadding(dp(context, 14f), dp(context, 12f), dp(context, 14f), dp(context, 12f))
            return v
        }
    }

    fun check(c: Context, text: String, checked: Boolean, onChange: (Boolean) -> Unit): android.widget.CheckBox =
        android.widget.CheckBox(c).apply {
            this.text = text
            this.isChecked = checked
            setTextColor(INK)
            textSize = 14f
            buttonTintList = android.content.res.ColorStateList.valueOf(BRAND)
            setOnCheckedChangeListener { _, v -> onChange(v) }
        }

    fun spinner(c: Context, items: List<String>, selected: String = ""): Spinner =
        Spinner(c).apply {
            adapter = InkAdapter(c, items)
            val idx = items.indexOf(selected)
            if (idx >= 0) setSelection(idx)
            background = rounded(WHITE, 8f, c, 1, LINE)
            setPadding(dp(c, 8f), dp(c, 6f), dp(c, 8f), dp(c, 6f))
        }

    fun label(c: Context, text: String): TextView = tv(c, text, 12f, MUTED).apply {
        setPadding(0, dp(c, 10f), 0, dp(c, 4f))
    }

    fun field(c: Context, parent: LinearLayout, label: String, value: String = "", numeric: Boolean = false, decimal: Boolean = false, multiline: Boolean = false): EditText {
        parent.addView(label(c, label))
        val e = et(c, label, value, numeric, decimal, multiline)
        parent.addView(e, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return e
    }

    fun card(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(WHITE, 12f, c, 1, LINE)
        setPadding(dp(c, 14f), dp(c, 12f), dp(c, 14f), dp(c, 12f))
    }

    fun gap(c: Context, h: Float = 10f): View = View(c).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(c, h))
    }

    fun rule(c: Context): View = View(c).apply {
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(c, 1f))
        setBackgroundColor(LINE)
    }

    fun row(c: Context): LinearLayout = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun toast(c: Context, msg: String) = Toast.makeText(c, msg, Toast.LENGTH_SHORT).show()

    fun kv(c: Context, k: String, v: String, boldValue: Boolean = false, valueColor: Int = INK): LinearLayout {
        val r = row(c)
        val t1 = tv(c, k, 13f, MUTED)
        val t2 = tv(c, v, 14f, valueColor, boldValue)
        t2.gravity = Gravity.END
        r.addView(t1, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        r.addView(t2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        r.setPadding(0, dp(c, 5f), 0, dp(c, 5f))
        return r
    }

    fun pill(c: Context, text: String, bg: Int = SOFT, fg: Int = BRAND): TextView =
        tv(c, text, 12f, fg, true).apply {
            background = rounded(bg, 20f, c)
            setPadding(dp(c, 10f), dp(c, 5f), dp(c, 10f), dp(c, 5f))
        }
}
