package com.mustafaiskender.sadelite

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.format.DateFormat
import android.util.AttributeSet
import android.util.TypedValue
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Ana sayfanın üstündeki özellik sayfaları. Parmakla yatay sürüklenir ve
 * bırakınca en yakın sayfaya oturur.
 */
class CarouselView(context: Context, attrs: AttributeSet?) : HorizontalScrollView(context, attrs) {

    var page = 0
        private set

    var onPageChanged: ((Int) -> Unit)? = null

    /** Parametre: dokunulan sayfanın sırası. */
    var onTap: ((Int) -> Unit)? = null
    var onLongPress: (() -> Unit)? = null

    private var downPage = 0
    private var flung = false

    private val strip: ViewGroup?
        get() = getChildAt(0) as? ViewGroup

    private val pageCount: Int
        get() = strip?.childCount ?: 0

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            onTap?.invoke(page)
            return true
        }

        override fun onLongPress(e: MotionEvent) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            onLongPress?.invoke()
        }
    })

    init {
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
    }

    fun showPage(index: Int) {
        page = index.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        scrollTo(page * width, 0)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // Her sayfa tam olarak carousel genişliğinde olsun.
        val pageWidth = MeasureSpec.getSize(widthMeasureSpec)
        strip?.let { for (i in 0 until it.childCount) it.getChildAt(i).layoutParams.width = pageWidth }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (changed) scrollTo(page * width, 0)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) beginGesture()
        return super.onInterceptTouchEvent(ev)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        detector.onTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) beginGesture()
        val handled = super.onTouchEvent(ev)
        val ended = ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL
        if (ended && !flung && width > 0) snapTo((scrollX + width / 2) / width)
        return handled
    }

    private fun beginGesture() {
        downPage = page
        flung = false
    }

    /** Hızlı kaydırma serbest akmaz; bir sonraki ya da önceki sayfaya gider. */
    override fun fling(velocityX: Int) {
        flung = true
        snapTo(downPage + if (velocityX > 0) 1 else -1)
    }

    private fun snapTo(target: Int) {
        val next = target.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        smoothScrollTo(next * width, 0)
        if (next != page) {
            page = next
            onPageChanged?.invoke(next)
        }
    }
}

/**
 * Carousel'deki elle çizilen sayfalar: tarih, hava durumu ve kurlar.
 * (İlk sayfa olan saat, [ClockCoverView]'ın küçük halidir.)
 */
@SuppressLint("ViewConstructor")
class FeaturePageView(context: Context, private val type: Int, private val feeds: Feeds) : View(context) {

    private val density = resources.displayMetrics.density
    private val cream = context.getColor(R.color.cream)
    private val dim = context.getColor(R.color.cream_dim)
    private val accent = context.getColor(R.color.accent)
    private val up = context.getColor(R.color.rate_up)
    private val down = context.getColor(R.color.rate_down)

    private val regular = Fonts.regular(context)
    private val medium = Fonts.medium(context)
    private val bold = Fonts.bold(context)

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun dp(value: Float) = value * density

    private fun sp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    private fun text(
        canvas: Canvas,
        value: String,
        x: Float,
        baseline: Float,
        size: Float,
        face: Typeface,
        color: Int,
        spacing: Float = 0f,
        align: Paint.Align = Paint.Align.LEFT,
    ) {
        paint.style = Paint.Style.FILL
        paint.typeface = face
        paint.textSize = size
        paint.letterSpacing = spacing
        paint.color = color
        paint.textAlign = align
        canvas.drawText(value, x, baseline, paint)
        paint.textAlign = Paint.Align.LEFT
    }

    private fun measure(value: String, size: Float, face: Typeface): Float {
        paint.typeface = face
        paint.textSize = size
        paint.letterSpacing = 0f
        return paint.measureText(value)
    }

    @SuppressLint("DrawAllocation") // Sayfa en çok dakikada birkaç kez çizilir; tahsisler önemsiz.
    override fun onDraw(canvas: Canvas) {
        val locale = Locale.getDefault()
        val left = dp(12f)
        val bottom = height - dp(8f)
        when (type) {
            TYPE_WEATHER -> drawWeather(canvas, locale, left, bottom)
            TYPE_RATES -> drawRates(canvas, locale, left)
            else -> drawDate(canvas, locale, left, bottom)
        }
    }

    /**
     * Büyük rakam, yanında küçük yazı ve altında kısa çizgi; tarih ve hava durumu aynı kalıbı
     * kullanır. Büyük rakamın üst kenarını döndürür; üstteki küçük başlık buna göre yerleşir.
     */
    private fun drawHero(canvas: Canvas, big: String, small: String, left: Float, barTop: Float): Float {
        paint.style = Paint.Style.FILL
        paint.color = cream
        canvas.drawRect(left, barTop, left + dp(44f), barTop + dp(2f), paint)

        val bigSize = sp(74f)
        val baseline = barTop - dp(14f)
        val bigWidth = measure(big, bigSize, bold)
        text(canvas, big, left - dp(3f), baseline, bigSize, bold, cream)
        text(canvas, small, left + bigWidth + dp(4f), baseline, sp(24f), medium, cream)
        return baseline - bigSize * 0.76f
    }

    /** Gün adı ve büyük tarih. */
    private fun drawDate(canvas: Canvas, locale: Locale, left: Float, bottom: Float) {
        val now = Date()
        val day = SimpleDateFormat("d", locale).format(now)
        val month = SimpleDateFormat("LLL", locale).format(now).trimEnd('.')
        val top = drawHero(canvas, day, month, left, bottom - dp(30f))
        val weekday = SimpleDateFormat("EEEE", locale).format(now).uppercase(locale)
        text(canvas, weekday, left, top - dp(16f), sp(10f), regular, dim, 0.2f)
    }

    /** Yer adı, büyük sıcaklık, durum ve günün en yüksek / en düşük değerleri. */
    private fun drawWeather(canvas: Canvas, locale: Locale, left: Float, bottom: Float) {
        val weather = feeds.weather
        if (weather == null) {
            val message = when {
                feeds.weatherLoading -> R.string.weather_loading
                feeds.weatherProblem == Feeds.PROBLEM_NO_PERMISSION -> R.string.weather_need_permission
                feeds.weatherProblem == Feeds.PROBLEM_NO_LOCATION -> R.string.weather_no_location
                feeds.weatherProblem == Feeds.PROBLEM_NETWORK -> R.string.weather_failed
                else -> R.string.weather_loading
            }
            val title = context.getString(R.string.weather_title).uppercase(locale)
            text(canvas, title, left, bottom - dp(40f), sp(10f), regular, dim, 0.2f)
            text(canvas, context.getString(message), left, bottom - dp(12f), sp(15f), regular, cream)
            return
        }

        val details = context.getString(
            R.string.weather_details,
            weather.high.roundToInt(), weather.low.roundToInt(), weather.feels.roundToInt(),
        ).uppercase(locale)
        val detailsBaseline = bottom - dp(4f)
        text(canvas, details, left, detailsBaseline, sp(10f), regular, dim, 0.14f)

        val condition = context.getString(conditionText(weather.code))
        val conditionBaseline = detailsBaseline - dp(20f)
        text(canvas, condition, left, conditionBaseline, sp(15f), medium, cream, 0.01f)

        val top = drawHero(canvas, "${weather.temp.roundToInt()}°", "", left, conditionBaseline - dp(28f))

        val placeBaseline = top - dp(16f)
        paint.color = accent
        canvas.drawCircle(left + dp(3f), placeBaseline - sp(10f) * 0.36f, dp(3f), paint)
        val place = weather.place.uppercase(locale)
        text(canvas, place, left + dp(14f), placeBaseline, sp(10f), regular, dim, 0.2f)
        // Open-Meteo, verinin gösterildiği yerde kaynağın belirtilmesini ister (CC BY 4.0).
        val placeWidth = paint.measureText(place)
        text(canvas, "·  OPEN-METEO.COM", left + dp(14f) + placeWidth + dp(8f), placeBaseline, sp(8f), regular, dim, 0.16f)
    }

    /** Dolar, euro, gram altın, BTC ve ETH; her satırda değer ve günlük değişim. */
    private fun drawRates(canvas: Canvas, locale: Locale, left: Float) {
        val rates = feeds.rates
        val title = context.getString(R.string.rates_title).uppercase(locale)
        val updated = if (feeds.ratesTime > 0) {
            val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
            "   ·   " + SimpleDateFormat(pattern, locale).format(Date(feeds.ratesTime))
        } else {
            ""
        }
        val rowHeight = dp(27f)
        val firstRow = height - dp(10f) - rowHeight * (Feeds.ORDER.size - 1)
        text(canvas, title + updated, left, firstRow - dp(30f), sp(10f), regular, dim, 0.2f)

        if (rates.isEmpty()) {
            text(canvas, context.getString(R.string.rates_loading), left, firstRow + dp(4f), sp(15f), regular, cream)
            return
        }

        // Değerler sağa yaslı tek bir sütunda durur; değişim onun hemen sağında.
        val valueRight = left + dp(140f)
        for ((i, rate) in rates.withIndex()) {
            val baseline = firstRow + rowHeight * i
            val label = context.getString(rateLabel(rate.id)).uppercase(locale)
            text(canvas, label, left, baseline, sp(10.5f), regular, dim, 0.12f)
            text(canvas, rateValue(rate, locale), valueRight, baseline, sp(15f), medium, cream, 0f, Paint.Align.RIGHT)

            val sign = if (rate.change >= 0) "+" else "−"
            val change = sign + String.format(locale, "%.2f", abs(rate.change))
            val color = when {
                abs(rate.change) < 0.005 -> dim
                rate.change > 0 -> up
                else -> down
            }
            text(canvas, change, valueRight + dp(8f), baseline, sp(10.5f), regular, color)
        }
    }

    private fun rateLabel(id: String) = when (id) {
        Feeds.USD -> R.string.rate_usd
        Feeds.EUR -> R.string.rate_eur
        Feeds.GOLD -> R.string.rate_gold
        Feeds.BTC -> R.string.rate_btc
        else -> R.string.rate_eth
    }

    private fun rateValue(rate: Rate, locale: Locale): String = when (rate.id) {
        Feeds.USD, Feeds.EUR -> String.format(locale, "%,.2f ₺", rate.value)
        Feeds.GOLD -> String.format(locale, "%,.0f ₺", rate.value)
        else -> String.format(locale, "%,.0f $", rate.value)
    }

    /** WMO hava kodunu kısa bir duruma çevirir. */
    private fun conditionText(code: Int) = when (code) {
        0 -> R.string.wx_clear
        1 -> R.string.wx_mostly_clear
        2 -> R.string.wx_partly_cloudy
        3 -> R.string.wx_overcast
        45, 48 -> R.string.wx_fog
        51, 53, 55, 56, 57 -> R.string.wx_drizzle
        61, 63, 65 -> R.string.wx_rain
        66, 67 -> R.string.wx_freezing_rain
        71, 73, 75, 77 -> R.string.wx_snow
        80, 81, 82 -> R.string.wx_showers
        85, 86 -> R.string.wx_snow_showers
        95, 96, 99 -> R.string.wx_thunder
        else -> R.string.wx_unknown
    }

    companion object {
        const val TYPE_DATE = 0
        const val TYPE_WEATHER = 1
        const val TYPE_RATES = 2
    }
}

/** Carousel'in hangi sayfada olduğunu gösteren küçük noktalar. */
class DotsView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    var count = 4
        set(value) {
            field = value
            requestLayout()
        }

    var selected = 0
        set(value) {
            field = value
            invalidate()
        }

    private val density = resources.displayMetrics.density
    private val radius = 2.5f * density
    private val gap = 7f * density
    private val padX = 9f * density
    private val padY = 6f * density
    private val color = context.getColor(R.color.cream)
    private val backing = context.getColor(R.color.backing)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = count * radius * 2 + (count - 1) * gap + padX * 2
        setMeasuredDimension(width.toInt() + 1, (radius * 2 + padY * 2).toInt() + 1)
    }

    override fun onDraw(canvas: Canvas) {
        // Açık renkli duvar kağıdında da seçilsin diye noktaların arkasında koyu bir hap durur.
        paint.color = backing
        canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), height / 2f, height / 2f, paint)
        paint.color = color
        for (i in 0 until count) {
            paint.alpha = if (i == selected) 255 else 95
            canvas.drawCircle(padX + radius + i * (radius * 2 + gap), height / 2f, radius, paint)
        }
    }
}
