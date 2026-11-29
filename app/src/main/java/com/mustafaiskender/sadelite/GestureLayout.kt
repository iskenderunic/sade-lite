package com.mustafaiskender.sadelite

import android.annotation.SuppressLint
import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/** Kök görünüm: dikey kaydırmaları yakalayıp launcher hareketlerine çevirir. */
class GestureLayout(context: Context, attrs: AttributeSet?) : FrameLayout(context, attrs) {

    /** Hareket işlenecek mi? Parametre: yukarı kaydırma ise true. */
    var shouldHandle: ((up: Boolean) -> Boolean)? = null
    var onSwipeUp: (() -> Unit)? = null
    var onSwipeDown: (() -> Unit)? = null

    private val slop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downX = 0f
    private var downY = 0f
    private var fired = false

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                fired = false
            }
            MotionEvent.ACTION_MOVE -> if (detect(ev)) return true
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_MOVE) detect(ev)
        return true
    }

    private fun detect(ev: MotionEvent): Boolean {
        if (fired) return false
        val dx = ev.x - downX
        val dy = ev.y - downY
        if (abs(dy) <= slop || abs(dy) < abs(dx) * 1.5f) return false
        val up = dy < 0
        if (shouldHandle?.invoke(up) != true) return false
        fired = true
        if (up) onSwipeUp?.invoke() else onSwipeDown?.invoke()
        return true
    }
}
