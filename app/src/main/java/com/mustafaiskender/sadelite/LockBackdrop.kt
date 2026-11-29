package com.mustafaiskender.sadelite

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.ImageView
import kotlin.math.max

/**
 * Kilit ekranı yüzünün (saatin) arkasındaki duvar kağıdı. Ana ekranınkinden bağımsızdır:
 * hiç olmayabilir (düz siyah), sabit bir fotoğraf ya da döngüde oynayan bir video olabilir.
 *
 * Video yalnızca saat ekranı gerçekten görünürken oynar; ekran kapanınca ya da kilit
 * açılınca oynatıcı tamamen bırakılır.
 */
class LockBackdrop(
    private val image: ImageView,
    private val video: TextureView,
    private val dim: View,
) {
    private val context = image.context
    private var choice = Prefs.LOCK_NONE
    private var active = false
    private var bitmap: Bitmap? = null
    private var player: MediaPlayer? = null
    private var surface: Surface? = null

    init {
        video.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) = update()

            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) {
                player?.let { fitVideo(it.videoWidth, it.videoHeight) }
            }

            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                releasePlayer()
                return true
            }

            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
        }
    }

    /** Hangi duvar kağıdının gösterileceği: Prefs.LOCK_* değerlerinden biri. */
    fun setChoice(value: String) {
        if (value == choice) return
        choice = value
        releasePlayer()
        image.setImageDrawable(null)
        bitmap?.recycle()
        bitmap = null
        update()
    }

    /** Saat ekranı görünür ve launcher öndeyken true verilir. */
    fun setActive(value: Boolean) {
        if (value == active) return
        active = value
        update()
    }

    /** Seçimin sabit görseli; video yüklenene kadar ve video olmayan seçimlerde gösterilir. */
    private fun photoAsset() = when (choice) {
        Prefs.LOCK_FLAME, Prefs.LOCK_FLAME_VIDEO -> "wallpapers/flame.jpg"
        Prefs.LOCK_OCEAN, Prefs.LOCK_FOAM_VIDEO -> "wallpapers/ocean.jpg"
        else -> null
    }

    private fun videoAsset() = when (choice) {
        Prefs.LOCK_FLAME_VIDEO -> "wallpapers/flame.mp4"
        Prefs.LOCK_FOAM_VIDEO -> "wallpapers/foam.mp4"
        else -> null
    }

    private fun update() {
        val photo = photoAsset()
        val clip = videoAsset()

        // Saatin okunması için duvar kağıdı hafifçe karartılır.
        dim.alpha = if (choice == Prefs.LOCK_NONE) 0f else DIM

        // Fotoğraf, videolu seçimlerde de altta durur: video ilk karesini verene kadar boşluk görünmez.
        if (photo == null) {
            image.visibility = View.GONE
        } else {
            image.visibility = View.VISIBLE
            if (bitmap == null) loadPhoto(photo)
        }

        if (clip == null) {
            video.visibility = View.GONE
            releasePlayer()
            return
        }
        video.visibility = View.VISIBLE
        if (!active) {
            releasePlayer()
        } else if (player == null) {
            startPlayer(clip)
        }
    }

    private fun loadPhoto(asset: String) {
        val requested = choice
        Thread {
            val decoded = try {
                val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                context.assets.open(asset).use { BitmapFactory.decodeStream(it, null, options) }
            } catch (e: Exception) {
                null
            }
            image.post {
                // Bu arada seçim değiştiyse eski fotoğrafı kullanma.
                if (decoded != null && requested == choice && bitmap == null) {
                    bitmap = decoded
                    image.setImageBitmap(decoded)
                } else {
                    decoded?.recycle()
                }
            }
        }.start()
    }

    private fun startPlayer(asset: String) {
        val texture = video.surfaceTexture ?: return
        try {
            val created = MediaPlayer()
            val target = Surface(texture)
            player = created
            surface = target
            created.setSurface(target)
            context.assets.openFd(asset).use { created.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            created.isLooping = true
            created.setVolume(0f, 0f)
            created.setOnVideoSizeChangedListener { _, width, height -> fitVideo(width, height) }
            created.setOnPreparedListener { if (player === it && active) it.start() }
            created.setOnErrorListener { _, _, _ -> true }
            created.prepareAsync()
        } catch (e: Exception) {
            // Video açılamazsa alttaki fotoğraf görünmeye devam eder.
            releasePlayer()
        }
    }

    /** Videoyu oranını bozmadan görünümü dolduracak şekilde ölçekler (kırparak sığdırma). */
    private fun fitVideo(videoWidth: Int, videoHeight: Int) {
        val viewWidth = video.width.toFloat()
        val viewHeight = video.height.toFloat()
        if (videoWidth <= 0 || videoHeight <= 0 || viewWidth <= 0f || viewHeight <= 0f) return
        val scale = max(viewWidth / videoWidth, viewHeight / videoHeight)
        val matrix = Matrix()
        matrix.setScale(videoWidth * scale / viewWidth, videoHeight * scale / viewHeight, viewWidth / 2f, viewHeight / 2f)
        video.setTransform(matrix)
    }

    private fun releasePlayer() {
        player?.let {
            try {
                it.release()
            } catch (e: Exception) {
                // Zaten bırakılmış.
            }
        }
        player = null
        surface?.release()
        surface = null
    }

    private companion object {
        const val DIM = 0.18f
    }
}
