package com.testsigma.smsforwarder

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.fragment.app.Fragment
import com.google.android.material.snackbar.Snackbar

/** Base for every screen: a scrolling column that rebuilds itself on resume and (optionally) on data changes. */
abstract class Screen : Fragment() {
    protected lateinit var box: LinearLayout
    protected open val observe = true
    private val listener: () -> Unit = { if (isAdded && view != null) render() }

    override fun onCreateView(i: LayoutInflater, c: ViewGroup?, s: Bundle?): View {
        val sv = ScrollView(requireContext()).apply { isFillViewport = true; clipToPadding = false; isVerticalScrollBarEnabled = false }
        box = Ui.vbox(requireContext(), 16); sv.addView(box); return sv
    }

    override fun onResume() { super.onResume(); render(); if (observe) Db.listeners.add(listener) }
    override fun onPause() { super.onPause(); Db.listeners.remove(listener) }

    private fun edits(v: View, out: MutableList<android.widget.EditText>) {
        if (v is android.widget.EditText) out.add(v) else if (v is ViewGroup) for (i in 0 until v.childCount) edits(v.getChildAt(i), out)
    }

    /** Rebuilds the screen but keeps whatever the user has typed, so leaving and returning never wipes a form. */
    fun render() {
        val before = mutableListOf<android.widget.EditText>().also { edits(box, it) }.map { it.text.toString() }
        box.removeAllViews(); build(box)
        if (before.isEmpty()) return
        val after = mutableListOf<android.widget.EditText>().also { edits(box, it) }
        if (after.size == before.size) after.forEachIndexed { i, e -> if (e.text.toString() != before[i]) e.setText(before[i]) }
    }
    abstract fun build(box: LinearLayout)

    val ctx get() = requireContext()
    protected val act get() = requireActivity() as MainActivity
    protected fun snack(msg: String) = view?.let { Snackbar.make(it, msg, Snackbar.LENGTH_LONG).show() }

    protected fun header(title: String, subtitle: String? = null, back: Boolean = false, trailing: View? = null) {
        val row = Ui.hbox(ctx)
        if (back) row.addView(Ui.icon(ctx, R.drawable.ic_back, 24, R.color.ts_text).apply {
            setPadding(Ui.dp(ctx, 8), Ui.dp(ctx, 8), Ui.dp(ctx, 8), Ui.dp(ctx, 8))
            layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 44), Ui.dp(ctx, 44)).apply { marginEnd = Ui.dp(ctx, 4) }
            setOnClickListener { act.back() } })
        val col = Ui.vbox(ctx)
        col.addView(Ui.text(ctx, title, if (back) 18f else 22f, true))
        if (subtitle != null) col.addView(Ui.muted(ctx, subtitle))
        row.addView(col, Ui.lp(ctx, 0, -2, 1f))
        if (trailing != null) row.addView(trailing)
        box.addView(row, Ui.lp(ctx, bottom = 16))
    }

    protected fun gap(dp: Int = 12) = box.addView(Ui.spacer(ctx, dp))
}
