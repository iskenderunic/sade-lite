package com.mustafaiskender.sadelite

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build

/** Uygulama ikonlarını launcher'ın tek renk diline çevirir. */
object IconStyler {

    const val MONO = 0
    const val ORIGINAL = 1
    const val NONE = 2

    /**
     * [fromPack]: ikon bir ikon paketinden geliyor. Paket ikonları kendi çizimiyle tam boy
     * kullanılır; tek renk modunda yalnızca launcher'ın krem tonuna boyanır.
     */
    fun render(icon: Drawable, size: Int, mode: Int, tint: Int, fromPack: Boolean = false): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        if (mode != MONO) {
            icon.setBounds(0, 0, size, size)
            icon.draw(canvas)
            return bitmap
        }

        // Android 13+: uygulamanın kendi tek renk ("themed icon") katmanı varsa onu kullan.
        val mono = if (!fromPack && Build.VERSION.SDK_INT >= 33 && icon is AdaptiveIconDrawable) {
            icon.monochrome
        } else {
            null
        }
        if (mono != null) {
            // Adaptif katman 108dp, görünen kısmı ortadaki 72dp: 1.5x büyütüp ortala.
            val extra = size / 4
            val layer = mono.mutate()
            layer.setBounds(-extra, -extra, size + extra, size + extra)
            layer.setTint(tint)
            layer.draw(canvas)
            if (!isSolidBlock(bitmap)) return bitmap
            // Bazı uygulamalar tek renk katmanına düz bir kare koyuyor; onu kullanma.
            bitmap.eraseColor(Color.TRANSPARENT)
        }

        // Tek renk katmanı yoksa: ikonu gri tonlamaya çevirip krem rengine boya.
        val inset = if (fromPack) 0 else size / 12
        val source = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        icon.setBounds(inset, inset, size - inset, size - inset)
        icon.draw(Canvas(source))

        val matrix = ColorMatrix().apply { setSaturation(0f) }
        matrix.postConcat(
            ColorMatrix().apply {
                setScale(Color.red(tint) / 255f, Color.green(tint) / 255f, Color.blue(tint) / 255f, 0.92f)
            }
        )
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) }
        canvas.drawBitmap(source, 0f, 0f, paint)
        source.recycle()
        return bitmap
    }

    /** Görselin neredeyse tamamı opaksa bir simge değil, düz bir bloktur. */
    private fun isSolidBlock(bitmap: Bitmap): Boolean {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val opaque = pixels.count { Color.alpha(it) > 128 }
        return opaque > pixels.size * 0.8f
    }
}
