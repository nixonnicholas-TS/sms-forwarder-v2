package com.testsigma.smsforwarder

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/** Small view-building helpers so screens read like layouts and follow the Testsigma theme. */
object Ui {
    fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()
    fun col(c: Context, r: Int) = ContextCompat.getColor(c, r)

    fun lp(c: Context, w: Int = -1, h: Int = -2, weight: Float = 0f, top: Int = 0, bottom: Int = 0, start: Int = 0, end: Int = 0) =
        LinearLayout.LayoutParams(w, h, weight).apply { setMargins(dp(c, start), dp(c, top), dp(c, end), dp(c, bottom)) }

    fun vbox(c: Context, pad: Int = 0) = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(c, pad), dp(c, pad), dp(c, pad), dp(c, pad)) }
    fun hbox(c: Context, center: Boolean = true) = LinearLayout(c).apply { orientation = LinearLayout.HORIZONTAL; if (center) gravity = Gravity.CENTER_VERTICAL }

    fun text(c: Context, s: String, size: Float = 14f, bold: Boolean = false, color: Int = R.color.ts_text) = TextView(c).apply {
        text = s; setTextSize(TypedValue.COMPLEX_UNIT_SP, size); setTextColor(col(c, color))
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    fun muted(c: Context, s: String, size: Float = 12f) = text(c, s, size, false, R.color.ts_text_secondary)

    fun shape(c: Context, fill: Int, radius: Int, stroke: Int = 0): GradientDrawable = GradientDrawable().apply {
        setColor(fill); cornerRadius = dp(c, radius).toFloat(); if (stroke != 0) setStroke(dp(c, 1), stroke)
    }

    fun card(c: Context, tint: Int? = null): Pair<MaterialCardView, LinearLayout> {
        val card = MaterialCardView(c)
        if (tint != null) card.setCardBackgroundColor(tint)
        val inner = vbox(c, 16); card.addView(inner, android.view.ViewGroup.LayoutParams(-1, -2))
        return card to inner
    }

    fun badge(c: Context, label: String, fg: Int, bg: Int) = TextView(c).apply {
        text = label; setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f); typeface = Typeface.DEFAULT_BOLD
        setTextColor(fg); background = shape(c, bg, 20); setPadding(dp(c, 10), dp(c, 3), dp(c, 10), dp(c, 3))
    }

    fun statusBadge(c: Context, status: String): TextView = when (status) {
        St.DELIVERED -> badge(c, "Delivered", col(c, R.color.ts_success), col(c, R.color.ts_success_container))
        St.FAILED -> badge(c, "Failed", col(c, R.color.ts_danger), col(c, R.color.ts_danger_container))
        St.PENDING -> badge(c, "Pending", col(c, R.color.ts_warning), col(c, R.color.ts_warning_container))
        else -> badge(c, "Skipped", col(c, R.color.ts_text_secondary), col(c, R.color.ts_primary_container))
    }

    fun button(c: Context, label: String, filled: Boolean = true, danger: Boolean = false, tonal: Boolean = false, onClick: () -> Unit) =
        MaterialButton(c, null, when { filled -> com.google.android.material.R.attr.materialButtonStyle; tonal -> com.google.android.material.R.attr.materialButtonOutlinedStyle; else -> androidx.appcompat.R.attr.borderlessButtonStyle }).apply {
            text = label; isAllCaps = false; cornerRadius = dp(c, 28); minimumHeight = dp(c, 52)
            if (danger) { if (filled) setBackgroundColor(col(c, R.color.ts_danger)) else setTextColor(col(c, R.color.ts_danger)) }
            setOnClickListener { onClick() }
        }

    fun small(c: Context, label: String, onClick: () -> Unit) = MaterialButton(c, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
        text = label; isAllCaps = false; cornerRadius = dp(c, 20); insetTop = 0; insetBottom = 0; minimumHeight = dp(c, 36); setOnClickListener { onClick() }
    }

    fun switch(c: Context, on: Boolean, onChange: (Boolean) -> Unit) = MaterialSwitch(c).apply {
        isChecked = on; setOnCheckedChangeListener { _, v -> onChange(v) }
    }

    fun icon(c: Context, res: Int, size: Int = 20, tint: Int = R.color.ts_primary) = ImageView(c).apply {
        setImageResource(res); setColorFilter(col(c, tint)); layoutParams = LinearLayout.LayoutParams(dp(c, size), dp(c, size))
    }

    fun tile(c: Context, res: Int, size: Int = 40, selected: Boolean = false): View = LinearLayout(c).apply {
        gravity = Gravity.CENTER
        background = shape(c, if (selected) col(c, R.color.ts_primary) else col(c, R.color.ts_primary_container), 14)
        addView(icon(c, res, size / 2, if (selected) R.color.ts_on_primary else R.color.ts_primary))
        layoutParams = LinearLayout.LayoutParams(dp(c, size), dp(c, size))
    }

    class Field(val layout: TextInputLayout, val edit: TextInputEditText) { val value get() = edit.text.toString().trim() }

    fun field(c: Context, label: String, value: String = "", helper: String? = null, type: Int = InputType.TYPE_CLASS_TEXT, multiline: Boolean = false, password: Boolean = false): Field {
        val l = TextInputLayout(c, null, com.google.android.material.R.attr.textInputOutlinedStyle).apply {
            hint = label; if (helper != null) setHelperText(helper)
            setBoxCornerRadii(dp(c, 16).toFloat(), dp(c, 16).toFloat(), dp(c, 16).toFloat(), dp(c, 16).toFloat())
            if (password) endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
        }
        val e = TextInputEditText(l.context).apply {
            setText(value)
            inputType = if (password) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD else type
            if (multiline) { inputType = inputType or InputType.TYPE_TEXT_FLAG_MULTI_LINE; minLines = 4; gravity = Gravity.TOP } else maxLines = 1
        }
        e.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO; l.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        l.addView(e); return Field(l, e)
    }

    fun section(c: Context, s: String) = text(c, s.uppercase(), 11f, true, R.color.ts_text_secondary).apply { letterSpacing = 0.08f }
    fun spacer(c: Context, h: Int) = View(c).apply { layoutParams = LinearLayout.LayoutParams(1, dp(c, h)) }
    fun divider(c: Context) = View(c).apply { setBackgroundColor(col(c, R.color.ts_outline)); layoutParams = LinearLayout.LayoutParams(-1, dp(c, 1)).apply { setMargins(0, dp(c, 12), 0, dp(c, 12)) } }

    fun fmtTime(ms: Long): String = java.text.SimpleDateFormat("MMM d, h:mm a", java.util.Locale.getDefault()).format(java.util.Date(ms))
    fun fmtShort(ms: Long): String {
        val now = System.currentTimeMillis()
        return if (now - ms < 86_400_000L) java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(ms)) else fmtTime(ms)
    }
}
