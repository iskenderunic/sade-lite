package com.mustafaiskender.sadelite

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Saat kapağı: ortada saat, etrafında dönen dakika ve saniye halkaları.
 * Geçerli dakika ve saniye, saatin sağındaki hapın içinde durur. Kilit ekranının yüzü olarak
 * gösterilir; çift dokununca kilit açma istenir.
 */
class ClockCoverView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    /** Pil yüzdesi; bilinmiyorsa -1. */
    var battery = -1
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    /** Altta gösterilen ipucu metni; null ise gösterilmez. */
    var hint: String? = null
        set(value) {
            if (field == value) return
            field = value
            invalidate()
        }

    var onDoubleTap: (() -> Unit)? = null

    /**
     * Küçük hal: ana sayfadaki carousel'in ilk sayfası. Yalnızca saat ve halkalar çizilir;
     * tarih, pil ve ipucu yoktur, dokunuşlar carousel'e bırakılır.
     */
    var compact = false
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val cream = context.getColor(R.color.cream)
    private val calendar = Calendar.getInstance()
    private val stepEase = OvershootInterpolator(1.4f)
    private val pill = RectF()
    private val batteryBox = RectF()
    private val redraw = Runnable { invalidate() }

    private var cachedDay = -1
    private var cachedLocale: Locale? = null
    private var dateText = ""
    private var weekdayText = ""

    private val medium = Fonts.medium(context)
    private val regular = Fonts.regular(context)

    private val hourPaint = textPaint(medium, Paint.Align.CENTER)
    private val labelPaint = textPaint(regular, Paint.Align.CENTER)
    private val valuePaint = textPaint(medium, Paint.Align.CENTER)
    private val sidePaint = textPaint(regular, Paint.Align.LEFT).apply { letterSpacing = 0.18f }
    private val smallPaint = textPaint(regular, Paint.Align.LEFT).apply { letterSpacing = 0.08f }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cream
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cream }

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent) = true

        override fun onDoubleTap(e: MotionEvent): Boolean {
            onDoubleTap?.invoke()
            return true
        }
    })

    private fun textPaint(face: Typeface, align: Paint.Align) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = cream
        typeface = face
        textAlign = align
    }

    @SuppressLint("DrawAllocation") // Yalnızca gün değişince tarih biçimleyici oluşturulur.
    override fun onDraw(canvas: Canvas) {
        val now = System.currentTimeMillis()
        calendar.timeZone = TimeZone.getDefault()
        calendar.timeInMillis = now
        val locale = Locale.getDefault()

        val hour = if (DateFormat.is24HourFormat(context)) {
            calendar.get(Calendar.HOUR_OF_DAY)
        } else {
            calendar.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        }
        val minute = calendar.get(Calendar.MINUTE)
        val second = calendar.get(Calendar.SECOND)
        val millis = calendar.get(Calendar.MILLISECOND)

        // Her saniyenin başında halka bir adım "tık" diye döner.
        val step = if (millis < STEP_MS) stepEase.getInterpolation(millis / STEP_MS.toFloat()) - 1f else 0f
        val secondPosition = second + step
        val minutePosition = minute + if (second == 0) step else 0f

        // Ölçüler 384dp genişliğe göre tasarlandı; ekrana göre ölçeklenir.
        // Küçük halde dış halka sayfanın yüksekliğine sığacak kadar küçülür.
        val u = if (compact) {
            min(height / 2f / (106f + 16f), 0.85f * density)
        } else {
            min(width / (384f * density), 1.3f) * density
        }
        // Saat, ana sayfadaki içerikle aynı sol kenara yaslanır; halkalar onun çevresinde döner.
        hourPaint.textSize = 46f * u
        val margin = if (compact) COMPACT_MARGIN_DP else LEFT_MARGIN_DP
        val cx = margin * density + hourPaint.measureText(two(hour)) / 2f
        val cy = if (compact) height / 2f else paddingTop + (height - paddingTop - paddingBottom) * 0.44f
        val minuteRadius = 66f * u
        val secondRadius = 106f * u

        if (!compact) drawDots(canvas, cx, cy, secondRadius + 36f * u, u)
        labelPaint.textSize = 11f * u
        drawRing(canvas, cx, cy, minuteRadius, minutePosition, u)
        drawRing(canvas, cx, cy, secondRadius, secondPosition, u)

        // Saat
        canvas.drawText(two(hour), cx, cy + centerShift(hourPaint), hourPaint)

        // Geçerli dakika ve saniyeyi çevreleyen hap
        pill.set(cx + minuteRadius - 17f * u, cy - 15f * u, cx + secondRadius + 17f * u, cy + 15f * u)
        linePaint.strokeWidth = 1.2f * u
        linePaint.alpha = 215
        canvas.drawRoundRect(pill, 15f * u, 15f * u, linePaint)
        valuePaint.textSize = 15f * u
        valuePaint.alpha = 255
        canvas.drawText(two(minute), cx + minuteRadius, cy + centerShift(valuePaint), valuePaint)
        valuePaint.alpha = 120
        canvas.drawText(two(second), cx + secondRadius, cy + centerShift(valuePaint), valuePaint)

        if (compact) {
            scheduleNextFrame(millis)
            return
        }

        // Sağda tarih ve gün (metinler günde bir kez üretilir)
        val dayKey = calendar.get(Calendar.YEAR) * 400 + calendar.get(Calendar.DAY_OF_YEAR)
        if (dayKey != cachedDay || locale != cachedLocale) {
            cachedDay = dayKey
            cachedLocale = locale
            dateText = SimpleDateFormat("d MMM yyyy", locale).format(calendar.time).uppercase(locale)
            weekdayText = SimpleDateFormat("EEEE", locale).format(calendar.time).uppercase(locale)
        }
        val sideX = cx + secondRadius + 56f * u
        sidePaint.typeface = regular
        sidePaint.textSize = 9.5f * u
        sidePaint.alpha = 150
        canvas.drawText(dateText, sideX, cy - 5f * u, sidePaint)
        sidePaint.typeface = medium
        sidePaint.textSize = 11f * u
        sidePaint.alpha = 235
        canvas.drawText(weekdayText, sideX, cy + 12f * u, sidePaint)

        drawFooter(canvas, u)
        scheduleNextFrame(millis)
    }

    /** Saniye başındaki dönüş sürerken her karede, sonra bir sonraki saniyede yeniden çizer. */
    private fun scheduleNextFrame(millis: Int) {
        removeCallbacks(redraw)
        if (millis < STEP_MS) postInvalidateOnAnimation() else postDelayed(redraw, 1001L - millis)
    }

    /** 0–59 değerlerini, [current] saat 3 yönüne gelecek şekilde bir çember üzerine dizer. */
    private fun drawRing(canvas: Canvas, cx: Float, cy: Float, radius: Float, current: Float, u: Float) {
        val shift = centerShift(labelPaint)
        val tickRadius = radius + 19f * u
        linePaint.strokeWidth = 1f * u
        for (value in 0 until 60) {
            var delta = value - current
            while (delta > 30f) delta -= 60f
            while (delta <= -30f) delta += 60f
            val distance = abs(delta)

            // Halka yukarı ve aşağı doğru sönerek kaybolur; hapın çevresi boş kalır.
            val fade = 1f - distance * 6f / VISIBLE_DEGREES
            if (fade <= 0f) continue
            val visible = fade * ((distance - 1.6f) / 1.4f).coerceIn(0f, 1f)
            if (visible <= 0f) continue

            // Büyük değerler yukarıda: zaman ilerledikçe halka aşağı doğru döner.
            val angle = Math.toRadians((-delta * 6f).toDouble())
            val cos = cos(angle).toFloat()
            val sin = sin(angle).toFloat()

            val major = value % 5 == 0
            val length = (if (major) 6f else 3f) * u
            linePaint.alpha = (visible * if (major) 150 else 80).toInt()
            canvas.drawLine(
                cx + tickRadius * cos, cy + tickRadius * sin,
                cx + (tickRadius + length) * cos, cy + (tickRadius + length) * sin,
                linePaint,
            )
            if (major) {
                // Rakamlar hapın kenarına değmesin diye çizgilerden biraz daha erken söner.
                val clear = ((distance - 2.6f) / 1.6f).coerceIn(0f, 1f)
                labelPaint.alpha = (fade * clear * 225).toInt()
                canvas.drawText(two(value), cx + radius * cos, cy + radius * sin + shift, labelPaint)
            }
        }
    }

    /** En dıştaki sabit, noktalı yay. */
    private fun drawDots(canvas: Canvas, cx: Float, cy: Float, radius: Float, u: Float) {
        var degrees = -VISIBLE_DEGREES
        while (degrees <= VISIBLE_DEGREES) {
            val fade = 1f - abs(degrees) / VISIBLE_DEGREES
            fillPaint.alpha = (fade * 70).toInt()
            val angle = Math.toRadians(degrees.toDouble())
            canvas.drawCircle(cx + radius * cos(angle).toFloat(), cy + radius * sin(angle).toFloat(), 0.8f * u, fillPaint)
            degrees += 3f
        }
    }

    /** Altta pil göstergesi ve (ilk kullanımda) ipucu. */
    private fun drawFooter(canvas: Canvas, u: Float) {
        val baseY = height - paddingBottom - 46f * density
        smallPaint.textSize = 10f * u

        if (battery >= 0) {
            val text = context.getString(R.string.percent_fmt, battery)
            val boxWidth = 8f * u
            val boxHeight = 14f * u
            val gap = 7f * u
            val total = boxWidth + gap + smallPaint.measureText(text)
            val left = (width - total) / 2f

            batteryBox.set(left, baseY - boxHeight / 2f, left + boxWidth, baseY + boxHeight / 2f)
            linePaint.strokeWidth = 1f * u
            linePaint.alpha = 130
            canvas.drawRoundRect(batteryBox, 2f * u, 2f * u, linePaint)
            val level = (boxHeight - 4f * u) * battery / 100f
            fillPaint.alpha = 150
            canvas.drawRect(
                batteryBox.left + 2f * u, batteryBox.bottom - 2f * u - level,
                batteryBox.right - 2f * u, batteryBox.bottom - 2f * u,
                fillPaint,
            )
            smallPaint.textAlign = Paint.Align.LEFT
            smallPaint.alpha = 130
            canvas.drawText(text, left + boxWidth + gap, baseY + centerShift(smallPaint), smallPaint)
        }

        hint?.let {
            smallPaint.textAlign = Paint.Align.CENTER
            smallPaint.alpha = 95
            canvas.drawText(it, width / 2f, baseY - 36f * density, smallPaint)
        }
    }

    private fun two(value: Int) = if (value < 10) "0$value" else value.toString()

    /** Metni verilen y'ye dikey ortalamak için taban çizgisi kayması. */
    private fun centerShift(paint: Paint) = -(paint.descent() + paint.ascent()) / 2f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (compact) return false
        detector.onTouchEvent(event)
        return true
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        removeCallbacks(redraw)
    }

    private companion object {
        /** Saatin sol kenardan uzaklığı; ana sayfadaki içerikle aynı hizadadır. */
        const val LEFT_MARGIN_DP = 28f

        /** Carousel sayfasının kendi sol boşluğu; sayfa zaten içerik hizasında başlar. */
        const val COMPACT_MARGIN_DP = 12f

        /** Saniye başındaki dönüş animasyonunun süresi. */
        const val STEP_MS = 320

        /** Halkanın saat 3 yönünden yukarı ve aşağı görünen açısı. */
        const val VISIBLE_DEGREES = 112f
    }
}
