package com.mustafaiskender.sadelite

import android.content.Context

/** Kalıcı ayarlar: favoriler, gizli uygulamalar ve görünüm tercihleri. */
class Prefs(context: Context) {

    private val sp = context.getSharedPreferences("sade", Context.MODE_PRIVATE)

    val favoritesInitialized: Boolean
        get() = sp.contains(KEY_FAVORITES)

    /** Sıralı favori listesi (AppEntry.key değerleri). */
    var favorites: List<String>
        get() = sp.getString(KEY_FAVORITES, null)
            ?.split('\n')
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        set(value) = sp.edit().putString(KEY_FAVORITES, value.joinToString("\n")).apply()

    var hidden: Set<String>
        get() = sp.getStringSet(KEY_HIDDEN, null)?.toSet() ?: emptySet()
        set(value) = sp.edit().putStringSet(KEY_HIDDEN, value).apply()

    /** Carousel'de en son açık kalan sayfa. */
    var carouselPage: Int
        get() = sp.getInt(KEY_PAGE, 0)
        set(value) = sp.edit().putInt(KEY_PAGE, value).apply()

    /** Kilit ekranında Sade'nin saati gösterilsin mi? Deneysel olduğu için varsayılan kapalı. */
    var coverEnabled: Boolean
        get() = sp.getBoolean(KEY_COVER, false)
        set(value) = sp.edit().putBoolean(KEY_COVER, value).apply()

    /** Kapak en az bir kez açıldıysa "çift dokun" ipucu artık gösterilmez. */
    var coverHintDone: Boolean
        get() = sp.getBoolean(KEY_COVER_HINT, false)
        set(value) = sp.edit().putBoolean(KEY_COVER_HINT, value).apply()

    /** İlk açılıştaki karşılama gösterildi mi? */
    var welcomeDone: Boolean
        get() = sp.getBoolean(KEY_WELCOME, false)
        set(value) = sp.edit().putBoolean(KEY_WELCOME, value).apply()

    /** DIM_ALPHAS içindeki indeks. Varsayılan tam siyah: duvar kağıdı görünmez. */
    var dim: Int
        get() = sp.getInt(KEY_DIM, DIM_ALPHAS.lastIndex).coerceIn(0, DIM_ALPHAS.lastIndex)
        set(value) = sp.edit().putInt(KEY_DIM, value).apply()

    var iconMode: Int
        get() = sp.getInt(KEY_ICONS, IconStyler.MONO)
        set(value) = sp.edit().putInt(KEY_ICONS, value).apply()

    /** Seçili ikon paketinin paket adı; null ise uygulamaların kendi ikonları kullanılır. */
    var iconPack: String?
        get() = sp.getString(KEY_ICON_PACK, null)
        set(value) = sp.edit().putString(KEY_ICON_PACK, value).apply()

    /** Fonts içindeki yazı tipi sabiti. */
    var font: Int
        get() = sp.getInt(KEY_FONT, Fonts.OUTFIT)
        set(value) = sp.edit().putInt(KEY_FONT, value).apply()

    /** true: hava durumu telefonun bulunduğu yer için; false: seçilen şehir için. */
    var weatherAuto: Boolean
        get() = sp.getBoolean(KEY_WEATHER_AUTO, true)
        set(value) = sp.edit().putBoolean(KEY_WEATHER_AUTO, value).apply()

    var weatherName: String
        get() = sp.getString(KEY_WEATHER_NAME, "") ?: ""
        set(value) = sp.edit().putString(KEY_WEATHER_NAME, value).apply()

    var weatherLat: Double
        get() = sp.getString(KEY_WEATHER_LAT, null)?.toDoubleOrNull() ?: 0.0
        set(value) = sp.edit().putString(KEY_WEATHER_LAT, value.toString()).apply()

    var weatherLon: Double
        get() = sp.getString(KEY_WEATHER_LON, null)?.toDoubleOrNull() ?: 0.0
        set(value) = sp.edit().putString(KEY_WEATHER_LON, value.toString()).apply()

    /** Son başarılı hava durumu ve kur yanıtları; açılışta hemen gösterilir. */
    var weatherCache: String?
        get() = sp.getString(KEY_WEATHER_CACHE, null)
        set(value) = sp.edit().putString(KEY_WEATHER_CACHE, value).apply()

    var ratesCache: String?
        get() = sp.getString(KEY_RATES_CACHE, null)
        set(value) = sp.edit().putString(KEY_RATES_CACHE, value).apply()

    var ratesTime: Long
        get() = sp.getLong(KEY_RATES_TIME, 0L)
        set(value) = sp.edit().putLong(KEY_RATES_TIME, value).apply()

    /** Ana ekrandaki canlı duvar kağıdının oynattığı video: VIDEO_* değerlerinden biri. */
    var homeVideo: String
        get() = sp.getString(KEY_HOME_VIDEO, null).takeIf { it == VIDEO_FLAME } ?: VIDEO_FOAM
        set(value) = sp.edit().putString(KEY_HOME_VIDEO, value).apply()

    /** Kilit ekranı yüzünün arkasındaki duvar kağıdı: LOCK_* değerlerinden biri. */
    var lockWallpaper: String
        get() = sp.getString(KEY_LOCK_WALLPAPER, LOCK_NONE) ?: LOCK_NONE
        set(value) = sp.edit().putString(KEY_LOCK_WALLPAPER, value).apply()

    var keyboardOnOpen: Boolean
        get() = sp.getBoolean(KEY_KEYBOARD, false)
        set(value) = sp.edit().putBoolean(KEY_KEYBOARD, value).apply()

    companion object {
        const val MAX_FAVORITES = 9

        // Değerler assets/wallpapers içindeki video dosyalarının adlarıdır.
        const val VIDEO_FLAME = "flame"
        const val VIDEO_FOAM = "foam"

        const val LOCK_NONE = "none"
        const val LOCK_FLAME = "flame"
        const val LOCK_FLAME_VIDEO = "flame_video"
        const val LOCK_OCEAN = "ocean"
        const val LOCK_FOAM_VIDEO = "foam_video"
        val DIM_ALPHAS = floatArrayOf(0.12f, 0.55f, 0.78f, 1f)

        private const val KEY_FAVORITES = "favorites"
        private const val KEY_HIDDEN = "hidden"
        private const val KEY_PAGE = "carousel_page"
        private const val KEY_COVER = "cover_enabled"
        private const val KEY_COVER_HINT = "cover_hint_done"
        private const val KEY_WELCOME = "welcome_done"
        private const val KEY_DIM = "dim"
        private const val KEY_ICONS = "icon_mode"
        private const val KEY_ICON_PACK = "icon_pack"
        private const val KEY_FONT = "font"
        private const val KEY_HOME_VIDEO = "home_video"
        private const val KEY_LOCK_WALLPAPER = "lock_wallpaper"
        private const val KEY_WEATHER_AUTO = "weather_auto"
        private const val KEY_WEATHER_NAME = "weather_name"
        private const val KEY_WEATHER_LAT = "weather_lat"
        private const val KEY_WEATHER_LON = "weather_lon"
        private const val KEY_WEATHER_CACHE = "weather_cache"
        private const val KEY_RATES_CACHE = "rates_cache"
        private const val KEY_RATES_TIME = "rates_time"
        private const val KEY_KEYBOARD = "keyboard_on_open"
    }
}
