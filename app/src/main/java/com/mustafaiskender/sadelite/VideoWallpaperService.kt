package com.mustafaiskender.sadelite

import android.media.MediaPlayer
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Sade ile gelen videolardan seçili olanı (okyanus ya da mavi alev) ana ekranın canlı duvar
 * kağıdı olarak döngüde oynatır. Launcher seçimi değiştirince [reload] ile yeni video yüklenir.
 *
 * Pil için video yalnızca gerçekten görünürken oynar: ekran kapalıyken ya da başka bir
 * uygulama öndeyken sistem haber verir; saat ekranı ve uygulama listesi gibi duvar kağıdını
 * örten Sade ekranlarında ise launcher [setObscured] ile durdurur.
 */
class VideoWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = VideoEngine()

    private inner class VideoEngine : Engine() {

        private var player: MediaPlayer? = null
        private var prepared = false
        private var surfaceReady = false
        private val refresh: (Boolean) -> Unit = { reload ->
            if (reload && surfaceReady) startPlayer(surfaceHolder) else updatePlayback()
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            listeners.add(refresh)
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            super.onSurfaceCreated(holder)
            surfaceReady = true
            startPlayer(holder)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            updatePlayback()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            surfaceReady = false
            releasePlayer()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            listeners.remove(refresh)
            releasePlayer()
            super.onDestroy()
        }

        private fun startPlayer(holder: SurfaceHolder) {
            releasePlayer()
            try {
                val created = MediaPlayer()
                player = created
                created.setSurface(holder.surface)
                val name = Prefs(applicationContext).homeVideo
                assets.openFd("wallpapers/$name.mp4").use {
                    created.setDataSource(it.fileDescriptor, it.startOffset, it.length)
                }
                created.isLooping = true
                created.setVolume(0f, 0f)
                // Video ekranla aynı oranda kırpıldı; yine de farklı ekranlarda boşluk kalmasın.
                created.setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                created.setOnPreparedListener {
                    prepared = true
                    updatePlayback()
                }
                created.setOnErrorListener { _, _, _ ->
                    prepared = false
                    true
                }
                created.prepareAsync()
            } catch (e: Exception) {
                // Video açılamazsa duvar kağıdı siyah kalır; launcher çalışmaya devam eder.
                releasePlayer()
            }
        }

        private fun updatePlayback() {
            val current = player ?: return
            if (!prepared) return
            val shouldPlay = isVisible && (isPreview || !obscured)
            try {
                if (shouldPlay && !current.isPlaying) current.start()
                if (!shouldPlay && current.isPlaying) current.pause()
            } catch (e: IllegalStateException) {
                // Oynatıcı serbest bırakılırken gelen geç çağrı; yok sayılır.
            }
        }

        private fun releasePlayer() {
            prepared = false
            player?.let {
                try {
                    it.release()
                } catch (e: Exception) {
                    // Zaten serbest bırakılmış.
                }
            }
            player = null
        }
    }

    companion object {
        /** Çalışan motorlara haber verir; parametre true ise video baştan yüklenir. */
        private val listeners = CopyOnWriteArraySet<(Boolean) -> Unit>()

        @Volatile
        private var obscured = false

        /** Launcher duvar kağıdını örten bir ekran gösterirken true verir; video o sırada bekler. */
        fun setObscured(value: Boolean) {
            if (obscured == value) return
            obscured = value
            for (listener in listeners) listener(false)
        }

        /** Seçili video değişti: çalışan duvar kağıdı yeni videoyu yüklesin. */
        fun reload() {
            for (listener in listeners) listener(true)
        }
    }
}
