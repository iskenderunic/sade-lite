package com.mustafaiskender.sadelite

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.exp
import kotlin.math.min

/**
 * Sağ kenardaki dikey harf şeridi. Parmak üzerinde gezdirildikçe harfler parmağın
 * çevresinde sola doğru dalga gibi kabarır; dalganın tepesindeki küçük yuvarlak
 * seçili harfi gösterir ve [onSection] çağrılır.
 *
 * [collapsed] iken (ana sayfa) harfler gizlidir, yalnızca küçük bir buton görünür.
 * Butona basılı tutup parmağı aşağı yukarı oynatınca harfler belirir ve dalga başlar.
 */
class AlphabetIndexView(context: Context, attrs: AttributeSet?) : View(context, attrs) {

    var sections: List<String> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            active = -1
            requestLayout()
            invalidate()
        }

    var onSection: ((String) -> Unit)? = null

    /** true: harfler gizli, yalnızca buton görünür. false: harfler hep görünür. */
    var collapsed = false
        set(value) {
            if (field == value) return
            field = value
            // Parmak hâlâ şeritteyken harfler kaybolmasın.
            if (!value || !touching) animateReveal(if (value) 0f else 1f)
        }

    private val density = resources.displayMetrics.density
    private val itemHeight = 19f * density
    private val touchWidth = 40f * density

    /** Dalganın tepe noktasında harfin sola kayma miktarı. */
    private val waveHeight = 46f * density

    /** Dalganın dikeydeki genişliği (Gauss eğrisinin sigması). */
    private val waveSpread = 34f * density
    private val knobRadius = 17f * density

    private val cream = context.getColor(R.color.cream)
    private val dim = context.getColor(R.color.cream_dim)
    private val ink = context.getColor(R.color.ink)

    private var active = -1
    private var touchY = 0f

    /** 0 = düz şerit, 1 = dalga tam kabarmış. */
    private var wave = 0f
    private var waveAnimator: ValueAnimator? = null

    /** Harflerin görünürlüğü: 0 = yalnızca buton, 1 = harfler. */
    private var reveal = 1f
    private var revealAnimator: ValueAnimator? = null
    private var touching = false

    private val buttonRadius = 15f * density
    private val buttonFill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val letterPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Fonts.regular(context)
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cream }
    private val knobTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Fonts.medium(context)
        color = ink
    }
    private val baseTextSize = sp(11f)

    private fun sp(value: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desired = (sections.size * itemHeight).toInt() + paddingTop + paddingBottom
        setMeasuredDimension(
            getDefaultSize(suggestedMinimumWidth, widthMeasureSpec),
            resolveSize(desired, heightMeasureSpec),
        )
    }

    private fun step(): Float {
        if (sections.isEmpty()) return itemHeight
        return min(itemHeight, (height - paddingTop - paddingBottom) / sections.size.toFloat())
    }

    private fun centerY(index: Int, step: Float) = paddingTop + step * index + step / 2f

    /** Butonun dikey konumu: başparmağın rahat eriştiği, ortanın biraz altı. */
    private var buttonCenterX: Float? = null
    private var buttonCenterY: Float? = null

    /**
     * Butonun merkezi, bu görünümün koordinatlarında. Ana sayfa bunu ilk favori satırının
     * yüksekliğine ve noktalı barın eksenine göre verir; null ise varsayılan konum kullanılır.
     */
    fun setButtonCenter(x: Float?, y: Float?) {
        if (buttonCenterX == x && buttonCenterY == y) return
        buttonCenterX = x
        buttonCenterY = y
        invalidate()
    }

    private fun buttonX() = buttonCenterX ?: (width - touchWidth / 2f)

    private fun buttonY() =
        buttonCenterY ?: (paddingTop + (height - paddingTop - paddingBottom) * BUTTON_POSITION)

    override fun onDraw(canvas: Canvas) {
        if (sections.isEmpty()) return
        val step = step()
        val baseX = width - touchWidth / 2f

        if (reveal < 0.99f) drawButton(canvas, buttonX(), buttonY(), 1f - reveal)
        if (reveal <= 0.01f) return

        for (i in sections.indices) {
            val y = centerY(i, step)
            // Parmağa yakın harfler daha çok kabarır, büyür ve parlar.
            val distance = y - touchY
            val lift = wave * exp(-(distance * distance) / (2f * waveSpread * waveSpread))
            letterPaint.textSize = baseTextSize * (1f + 0.45f * lift)
            letterPaint.color = blend(dim, cream, lift)
            letterPaint.alpha = (letterPaint.alpha * reveal).toInt()
            letterPaint.isFakeBoldText = i == active
            val shift = -(letterPaint.descent() + letterPaint.ascent()) / 2f
            canvas.drawText(sections[i], baseX - waveHeight * lift, y + shift, letterPaint)
        }

        // Dalganın tepesindeki yuvarlak: seçili harfi gösterir, parmağı takip eder.
        if (wave > 0.01f && active in sections.indices) {
            val top = centerY(0, step)
            val bottom = centerY(sections.lastIndex, step)
            val y = touchY.coerceIn(top, bottom)
            val x = baseX - waveHeight * wave - knobRadius - 12f * density
            knobPaint.alpha = (wave * 255).toInt()
            canvas.drawCircle(x, y, knobRadius * wave, knobPaint)
            knobTextPaint.textSize = sp(15f) * wave
            knobTextPaint.alpha = (wave * 255).toInt()
            val shift = -(knobTextPaint.descent() + knobTextPaint.ascent()) / 2f
            canvas.drawText(sections[active], x, y + shift, knobTextPaint)
        }
    }

    /** Siyah daire içinde beyaz daire: basılı tutup kaydırınca harfler açılır. */
    private fun drawButton(canvas: Canvas, x: Float, y: Float, alpha: Float) {
        buttonFill.color = ink
        buttonFill.alpha = (alpha * 235).toInt()
        canvas.drawCircle(x, y, buttonRadius, buttonFill)
        buttonFill.color = cream
        buttonFill.alpha = (alpha * 255).toInt()
        canvas.drawCircle(x, y, buttonRadius * 0.36f, buttonFill)
    }

    /** Dokunuş bu görünümün alacağı bölgede mi? Dışındaki her şey alttaki içeriğe geçer. */
    private fun accepts(event: MotionEvent): Boolean {
        if (sections.isEmpty()) return false
        if (!collapsed) return event.x >= width - touchWidth
        // Ana sayfada yalnızca butonun çevresi.
        val reach = buttonRadius + 14f * density
        return event.x in (buttonX() - reach)..(buttonX() + reach) &&
            event.y in (buttonY() - reach)..(buttonY() + reach)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (!accepts(event)) return false
                parent?.requestDisallowInterceptTouchEvent(true)
                touching = true
                touchY = event.y
                animateReveal(1f)
                animateWave(1f, 140)
                select(event.y)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                touchY = event.y
                select(event.y)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touching = false
                animateWave(0f, 260)
                if (collapsed) animateReveal(0f)
            }
        }
        return true
    }

    private fun animateReveal(target: Float) {
        revealAnimator?.cancel()
        if (reveal == target) return
        revealAnimator = ValueAnimator.ofFloat(reveal, target).apply {
            duration = 180
            addUpdateListener {
                reveal = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun animateWave(target: Float, duration: Long) {
        waveAnimator?.cancel()
        waveAnimator = ValueAnimator.ofFloat(wave, target).apply {
            this.duration = duration
            interpolator = DecelerateInterpolator()
            addUpdateListener {
                wave = it.animatedValue as Float
                // Yalnızca dalga sönerken seçimi bırak; kabarırken ilk kare de 0 gelir.
                if (target == 0f && wave <= 0f) active = -1
                invalidate()
            }
            start()
        }
    }

    private fun select(y: Float) {
        val i = ((y - paddingTop) / step()).toInt().coerceIn(0, sections.lastIndex)
        if (i == active) return
        active = i
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onSection?.invoke(sections[i])
    }

    /** İki rengi [amount] oranında karıştırır (0 = from, 1 = to). */
    private fun blend(from: Int, to: Int, amount: Float): Int {
        val t = amount.coerceIn(0f, 1f)
        val a = (from ushr 24) + (((to ushr 24) - (from ushr 24)) * t).toInt()
        val r = ((from shr 16) and 0xFF) + ((((to shr 16) and 0xFF) - ((from shr 16) and 0xFF)) * t).toInt()
        val g = ((from shr 8) and 0xFF) + ((((to shr 8) and 0xFF) - ((from shr 8) and 0xFF)) * t).toInt()
        val b = (from and 0xFF) + (((to and 0xFF) - (from and 0xFF)) * t).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        waveAnimator?.cancel()
        revealAnimator?.cancel()
    }

    private companion object {
        /** Butonun şerit yüksekliğine oranla dikey konumu. */
        const val BUTTON_POSITION = 0.62f
    }
}
