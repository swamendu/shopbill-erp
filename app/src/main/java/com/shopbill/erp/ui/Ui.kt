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
    const val INK = 0xFF111111.toInt()
    const val BRAND = 0xFF0B5D3B.toInt()
    const val BRAND_DARK = 0xFF084029.toInt()
    const val MUTED = 0xFF6B6B6B.toInt()
    const val LINE = 0xFFDDDDD8.toInt()
    const val PAPER = 0xFFF7F7F5.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val DANGER = 0xFFB3261E.toInt()
    const val SOFT = 0xFFEAF3EE.toInt()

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

    fun spinner(c: Context, items: List<String>, selected: String = ""): Spinner =
        Spinner(c).apply {
            adapter = ArrayAdapter(c, android.R.layout.simple_spinner_item, items).also {
                it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            }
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
