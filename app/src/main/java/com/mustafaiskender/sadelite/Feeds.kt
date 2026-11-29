package com.mustafaiskender.sadelite

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** Bir yerin o anki hava durumu. Sıcaklıklar °C. */
class Weather(
    val place: String,
    val temp: Double,
    val feels: Double,
    /** WMO hava kodu (0 açık, 3 kapalı, 61 yağmur...). */
    val code: Int,
    val high: Double,
    val low: Double,
    val time: Long,
) {
    fun toJson(): String = JSONObject()
        .put("place", place).put("temp", temp).put("feels", feels).put("code", code)
        .put("high", high).put("low", low).put("time", time)
        .toString()

    companion object {
        fun fromJson(text: String?): Weather? = try {
            val o = JSONObject(text ?: return null)
            Weather(
                o.getString("place"), o.getDouble("temp"), o.getDouble("feels"), o.getInt("code"),
                o.getDouble("high"), o.getDouble("low"), o.getLong("time"),
            )
        } catch (e: Exception) {
            null
        }
    }
}

/** Tek bir kur satırı. [change] günlük değişim, yüzde olarak. */
class Rate(val id: String, val value: Double, val change: Double)

class Place(val name: String, val region: String, val lat: Double, val lon: Double)

/**
 * İnternetten gelen veriler: hava durumu ve kurlar. Sonuçlar önbelleğe yazılır,
 * böylece launcher açılır açılmaz son bilinen değerler görünür.
 *
 * Kaynaklar (hiçbiri anahtar ya da hesap istemez):
 *  - Hava durumu ve şehir arama: open-meteo.com
 *  - Dolar, euro, gram altın: finans.truncgil.com
 *  - BTC ve ETH: api.binance.com
 */
class Feeds(private val context: Context, private val prefs: Prefs) {

    var weather: Weather? = Weather.fromJson(prefs.weatherCache)
        private set

    var weatherProblem = PROBLEM_NONE
        private set

    var weatherLoading = false
        private set

    var rates: List<Rate> = parseRates(prefs.ratesCache)
        private set

    var ratesTime: Long = prefs.ratesTime
        private set

    private var ratesLoading = false
    private val executor = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    // region Hava durumu

    fun hasLocationPermission() =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Hava durumu konumu değişti: eski yerin verisi gösterilmesin. */
    fun forgetWeather() {
        weather = null
        prefs.weatherCache = null
        weatherProblem = PROBLEM_NONE
    }

    /** Veri eskiyse (ya da [force] ise) hava durumunu yeniler; bitince [onDone] ana iş parçacığında çağrılır. */
    fun refreshWeather(force: Boolean, onDone: () -> Unit) {
        val current = weather
        val fresh = current != null && System.currentTimeMillis() - current.time < WEATHER_MAX_AGE_MS
        if (weatherLoading || (!force && fresh)) return
        weatherLoading = true
        executor.execute {
            var result: Weather? = null
            val problem = try {
                val place = resolvePlace()
                if (place == null) {
                    if (hasLocationPermission()) PROBLEM_NO_LOCATION else PROBLEM_NO_PERMISSION
                } else {
                    result = fetchWeather(place)
                    PROBLEM_NONE
                }
            } catch (e: Exception) {
                PROBLEM_NETWORK
            }
            main.post {
                weatherLoading = false
                weatherProblem = problem
                result?.let {
                    weather = it
                    prefs.weatherCache = it.toJson()
                }
                onDone()
            }
        }
    }

    /** Seçili şehir ya da (otomatik moddaysa) telefonun bulunduğu yer. */
    private fun resolvePlace(): Place? {
        if (!prefs.weatherAuto) return Place(prefs.weatherName, "", prefs.weatherLat, prefs.weatherLon)
        if (!hasLocationPermission()) return null
        val location = currentLocation() ?: return null
        // Servise yaklaşık konum yeter: iki ondalık basamak yaklaşık 1 km eder.
        val lat = (location.latitude * 100).roundToInt() / 100.0
        val lon = (location.longitude * 100).roundToInt() / 100.0
        return Place(placeName(lat, lon), "", lat, lon)
    }

    @SuppressLint("MissingPermission") // Çağıran resolvePlace izni kontrol ediyor.
    private fun currentLocation(): Location? {
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        var best: Location? = null
        for (provider in manager.getProviders(true)) {
            val known = try {
                manager.getLastKnownLocation(provider)
            } catch (e: Exception) {
                null
            } ?: continue
            if (best == null || known.time > best.time) best = known
        }
        if (best != null && System.currentTimeMillis() - best.time < LOCATION_MAX_AGE_MS) return best

        // Bilinen son konum yok ya da çok eski: sistemden bir kez taze konum iste.
        if (Build.VERSION.SDK_INT >= 30) {
            val candidates = ArrayList<String>()
            if (Build.VERSION.SDK_INT >= 31) candidates += LocationManager.FUSED_PROVIDER
            candidates += LocationManager.NETWORK_PROVIDER
            val provider = candidates.firstOrNull {
                try {
                    manager.isProviderEnabled(it)
                } catch (e: Exception) {
                    false
                }
            }
            if (provider != null) {
                val latch = CountDownLatch(1)
                var fresh: Location? = null
                try {
                    manager.getCurrentLocation(provider, null, context.mainExecutor) {
                        fresh = it
                        latch.countDown()
                    }
                    latch.await(10, TimeUnit.SECONDS)
                } catch (e: Exception) {
                    // Aşağıda eldeki en iyi konuma düşülür.
                }
                fresh?.let { return it }
            }
        }
        return best
    }

    @Suppress("DEPRECATION") // Arka plan iş parçacığındayız; eşzamanlı sürüm burada uygun.
    private fun placeName(lat: Double, lon: Double): String {
        val fallback = context.getString(R.string.weather_my_location)
        if (!Geocoder.isPresent()) return fallback
        return try {
            val address = Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()
            address?.locality ?: address?.subAdminArea ?: address?.adminArea ?: fallback
        } catch (e: Exception) {
            fallback
        }
    }

    private fun fetchWeather(place: Place): Weather {
        val url = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                "&current=temperature_2m,apparent_temperature,weather_code" +
                "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
            place.lat, place.lon,
        )
        val json = JSONObject(httpGet(url))
        val current = json.getJSONObject("current")
        val daily = json.getJSONObject("daily")
        return Weather(
            place = place.name,
            temp = current.getDouble("temperature_2m"),
            feels = current.getDouble("apparent_temperature"),
            code = current.getInt("weather_code"),
            high = daily.getJSONArray("temperature_2m_max").getDouble(0),
            low = daily.getJSONArray("temperature_2m_min").getDouble(0),
            time = System.currentTimeMillis(),
        )
    }

    /** Ada göre şehir arar. Ağ hatasında [onResult] null alır. */
    fun searchPlaces(query: String, onResult: (List<Place>?) -> Unit) {
        executor.execute {
            val places = try {
                val language = Locale.getDefault().language.ifEmpty { "en" }
                val url = "https://geocoding-api.open-meteo.com/v1/search?count=6&format=json" +
                    "&language=$language&name=" + URLEncoder.encode(query, "UTF-8")
                val results = JSONObject(httpGet(url)).optJSONArray("results") ?: JSONArray()
                List(results.length()) { i ->
                    val o = results.getJSONObject(i)
                    val region = listOf(o.optString("admin1"), o.optString("country"))
                        .filter { it.isNotEmpty() }
                        .joinToString(", ")
                    Place(o.getString("name"), region, o.getDouble("latitude"), o.getDouble("longitude"))
                }
            } catch (e: Exception) {
                null
            }
            main.post { onResult(places) }
        }
    }

    // endregion

    // region Kurlar

    /** Kurlar eskiyse (ya da [force] ise) yeniler. Bir kaynak yanıt vermezse onun eski değerleri kalır. */
    fun refreshRates(force: Boolean, onDone: () -> Unit) {
        if (ratesLoading || (!force && System.currentTimeMillis() - ratesTime < RATES_MAX_AGE_MS)) return
        ratesLoading = true
        executor.execute {
            val merged = HashMap<String, Rate>()
            for (rate in rates) merged[rate.id] = rate
            var updated = false

            try {
                val json = JSONObject(httpGet("https://finans.truncgil.com/v4/today.json"))
                for ((id, key) in listOf(USD to "USD", EUR to "EUR", GOLD to "GRA")) {
                    val o = json.optJSONObject(key) ?: continue
                    merged[id] = Rate(id, o.getDouble("Selling"), o.optDouble("Change", 0.0))
                    updated = true
                }
            } catch (e: Exception) {
                // Döviz kaynağı yanıt vermedi; eski değerler kalır.
            }

            try {
                val symbols = URLEncoder.encode("[\"BTCUSDT\",\"ETHUSDT\"]", "UTF-8")
                val array = JSONArray(httpGet("https://api.binance.com/api/v3/ticker/24hr?symbols=$symbols"))
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    val id = if (o.getString("symbol") == "BTCUSDT") BTC else ETH
                    merged[id] = Rate(id, o.getString("lastPrice").toDouble(), o.getString("priceChangePercent").toDouble())
                    updated = true
                }
            } catch (e: Exception) {
                // Kripto kaynağı yanıt vermedi; eski değerler kalır.
            }

            main.post {
                ratesLoading = false
                if (updated) {
                    rates = ORDER.mapNotNull { merged[it] }
                    ratesTime = System.currentTimeMillis()
                    prefs.ratesCache = JSONArray().apply {
                        for (rate in rates) put(JSONObject().put("id", rate.id).put("value", rate.value).put("change", rate.change))
                    }.toString()
                    prefs.ratesTime = ratesTime
                }
                onDone()
            }
        }
    }

    private fun parseRates(text: String?): List<Rate> = try {
        val array = JSONArray(text ?: "[]")
        List(array.length()) { i ->
            val o = array.getJSONObject(i)
            Rate(o.getString("id"), o.getDouble("value"), o.getDouble("change"))
        }
    } catch (e: Exception) {
        emptyList()
    }

    // endregion

    private fun httpGet(address: String): String {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("User-Agent", "Sade-Launcher")
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val USD = "USD"
        const val EUR = "EUR"
        const val GOLD = "GOLD"
        const val BTC = "BTC"
        const val ETH = "ETH"
        val ORDER = listOf(USD, EUR, GOLD, BTC, ETH)

        const val PROBLEM_NONE = 0
        const val PROBLEM_NO_PERMISSION = 1
        const val PROBLEM_NO_LOCATION = 2
        const val PROBLEM_NETWORK = 3

        const val WEATHER_MAX_AGE_MS = 30L * 60 * 1000
        const val RATES_MAX_AGE_MS = 60L * 1000
        const val LOCATION_MAX_AGE_MS = 3L * 60 * 60 * 1000
    }
}
