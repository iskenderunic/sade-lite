package com.mustafaiskender.sadelite

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.AppOpsManager
import android.app.KeyguardManager
import android.app.WallpaperManager
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateFormat
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

class MainActivity : Activity() {

    private lateinit var prefs: Prefs
    private lateinit var repository: AppRepository
    private lateinit var launcherApps: LauncherApps
    private lateinit var inputMethods: InputMethodManager
    private lateinit var keyguard: KeyguardManager

    private lateinit var root: GestureLayout
    private lateinit var scrim: View
    private lateinit var home: View
    private lateinit var carousel: CarouselView
    private lateinit var cover: View
    private lateinit var clock: ClockCoverView
    private lateinit var lockBackdrop: LockBackdrop
    private val pages = ArrayList<View>()
    private lateinit var feeds: Feeds
    private lateinit var dateView: TextView
    private lateinit var dots: DotsView
    private lateinit var favoritesView: LinearLayout
    private lateinit var drawer: View
    private lateinit var search: EditText
    private lateinit var drawerTitle: TextView
    private lateinit var list: ListView
    private lateinit var index: AlphabetIndexView

    /** Kurulu tüm uygulamalar (gizliler dahil), alfabetik. */
    private var allApps: List<AppEntry> = emptyList()

    /** Gizli olmayanlar. */
    private var visibleApps: List<AppEntry> = emptyList()

    /** Listede o an gösterilenler (arama filtresi uygulanmış). */
    private var shownApps: List<AppEntry> = emptyList()

    /** Bölüm harfi -> visibleApps içindeki ilk indeks. */
    private var sectionStart: Map<String, Int> = emptyMap()

    /** Saat kapağı mı görünüyor? Kapak açıkken ana sayfa ve liste gizlidir. */
    private var coverShown = false
    private var drawerOpen = false

    /** Liste, bütün uygulamalar yerine son kullanılanları gösteriyor. */
    private var recentsMode = false
    private var receiverRegistered = false

    /** onStart ile onStop arasında true; kilit ekranı videosu yalnızca bu sırada oynar. */
    private var started = false
    private var battery = -1

    /** Ekran son açıldığında telefon kilitliydi; kilit açılınca ana sayfaya geçilecek. */
    private var sawLocked = false

    /** Açık menü; ekran kapanınca kilit ekranında görünmesin diye kapatılır. */
    private var activeDialog: AlertDialog? = null

    /** Sistem seçicisi açılmadan önceki ana ekran duvar kağıdı kimliği. */
    private var wallpaperIdBeforeChooser = NO_WALLPAPER_ID
    private val adapter = AppAdapter()
    private var backCallback: OnBackInvokedCallback? = null

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                updateBattery(intent)
            } else {
                refreshClock()
            }
        }
    }

    /** Ekran kapanınca saate döner, kilit açılınca ana sayfayı gösterir. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOff()
                Intent.ACTION_SCREEN_ON -> if (keyguard.isKeyguardLocked) sawLocked = true
                // Yalnızca sistem gönderebilir: kilit az önce açıldı.
                Intent.ACTION_USER_PRESENT -> if (sawLocked) {
                    sawLocked = false
                    showHome(animate = false, unlocked = true)
                }
            }
        }
    }

    private val reloadRunnable = Runnable { loadApps() }

    /** Launcher görünürken hava durumunu ve kurları belirli aralıklarla tazeler. */
    private val feedTicker = object : Runnable {
        override fun run() {
            refreshFeeds()
            root.postDelayed(this, FEED_TICK_MS)
        }
    }

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = scheduleReload()
        override fun onPackageAdded(packageName: String, user: UserHandle) = scheduleReload()
        override fun onPackageChanged(packageName: String, user: UserHandle) = scheduleReload()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            scheduleReload()

        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            scheduleReload()
    }

    // region Yaşam döngüsü

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        repository = AppRepository(applicationContext)
        feeds = Feeds(applicationContext, prefs)
        launcherApps = getSystemService(LauncherApps::class.java)
        inputMethods = getSystemService(InputMethodManager::class.java)
        keyguard = getSystemService(KeyguardManager::class.java)

        // Görünümler yazı tipini oluşturulurken okur.
        Fonts.use(prefs.font)
        setContentView(R.layout.activity_main)
        // setContentView'dan sonra: pencere temadaki varsayılanları o sırada okuyup üstüne yazıyor.
        setUpWindow()

        root = findViewById(R.id.root)
        scrim = findViewById(R.id.scrim)
        home = findViewById(R.id.home)
        carousel = findViewById(R.id.carousel)
        cover = findViewById(R.id.cover)
        clock = findViewById(R.id.clock)
        lockBackdrop = LockBackdrop(findViewById(R.id.lock_image), findViewById(R.id.lock_video), findViewById(R.id.lock_dim))
        lockBackdrop.setChoice(prefs.lockWallpaper)
        dateView = findViewById(R.id.date)
        dots = findViewById(R.id.dots)
        favoritesView = findViewById(R.id.favorites)
        drawer = findViewById(R.id.drawer)
        search = findViewById(R.id.search)
        drawerTitle = findViewById(R.id.drawer_title)
        list = findViewById(R.id.list)
        index = findViewById(R.id.index)

        dateView.typeface = Fonts.regular(this)
        // Favoriler ya da bar yer değiştirdikçe buton da onlarla birlikte hizalanır.
        val realign = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> alignIndexButton() }
        favoritesView.addOnLayoutChangeListener(realign)
        dots.addOnLayoutChangeListener(realign)
        index.addOnLayoutChangeListener(realign)
        search.typeface = Fonts.light(this)
        drawerTitle.typeface = Fonts.regular(this)
        setUpInsets()
        setUpHome()
        setUpDrawer()
        setUpBack()

        // Saat yalnızca kilit ekranının yüzüdür; telefon açıkken doğrudan ana sayfa gelir.
        sawLocked = keyguard.isKeyguardLocked
        coverShown = prefs.coverEnabled && sawLocked
        applyScreen(animate = false)
        if (!prefs.welcomeDone && !coverShown) root.post { showWelcome() }

        val screenEvents = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(screenReceiver, screenEvents, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(screenReceiver, screenEvents)
        }
        launcherApps.registerCallback(packageCallback)
        loadApps()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        val sticky = if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(statusReceiver, filter)
        }
        receiverRegistered = true
        started = true
        lockBackdrop.setActive(coverShown)
        sticky?.let(::updateBattery)
        refreshClock()
        refreshFeeds()
        root.postDelayed(feedTicker, FEED_TICK_MS)
        lightenDimIfWallpaperChanged()

        // Kilitliyken ana sayfa hiçbir zaman görünmemeli.
        if (keyguard.isKeyguardLocked) {
            sawLocked = true
            showCover(animate = false)
        }
    }

    override fun onStop() {
        super.onStop()
        if (receiverRegistered) {
            unregisterReceiver(statusReceiver)
            receiverRegistered = false
        }
        root.removeCallbacks(feedTicker)
        started = false
        lockBackdrop.setActive(false)
        // Bir uygulamadan geri dönüldüğünde ana ekran görünsün.
        closeDrawer(animate = false)
    }

    override fun onDestroy() {
        super.onDestroy()
        launcherApps.unregisterCallback(packageCallback)
        unregisterReceiver(screenReceiver)
        root.removeCallbacks(reloadRunnable)
        if (Build.VERSION.SDK_INT >= 33) {
            backCallback?.let(onBackInvokedDispatcher::unregisterOnBackInvokedCallback)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (!intent.hasCategory(Intent.CATEGORY_HOME)) return
        // Başka bir uygulamadan dönülüyorsa ana sayfa olduğu gibi kalır.
        val alreadyHere = hasWindowFocus() && intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT == 0
        when {
            drawerOpen -> closeDrawer(animate = alreadyHere)
            // Saat ekranındayken ana ekran tuşu kilidi açmayı ister.
            coverShown -> showHome()
        }
    }

    @Deprecated("Android 13 öncesi için; yenilerde setUpBack() kullanılır")
    override fun onBackPressed() {
        handleBack()
    }

    /** Geri yalnızca uygulama listesini kapatır; launcher'dan çıkılmaz. */
    private fun handleBack() {
        closeDrawer()
    }

    private fun onScreenOff() {
        sawLocked = false
        activeDialog?.dismiss()
        activeDialog = null
        // Ekran başka bir uygulama öndeyken kapanırsa sistemin kendi kilit ekranı görünür:
        // Android, arka plandaki bir uygulamanın kendini öne getirmesine izin vermez.
        showCover(animate = false)
    }

    // endregion

    // region Kurulum

    @Suppress("DEPRECATION")
    private fun setUpWindow() {
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    @Suppress("DEPRECATION")
    private fun setUpInsets() {
        root.setOnApplyWindowInsetsListener { _, insets ->
            val top: Int
            val bottom: Int
            val bottomWithKeyboard: Int
            if (Build.VERSION.SDK_INT >= 30) {
                // Çubuklar gizliyken de aynı değerler: saat ekranında durum çubuğu gizlenince düzen oynamasın.
                val bars = insets.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                )
                top = bars.top
                bottom = bars.bottom
                bottomWithKeyboard = max(bars.bottom, insets.getInsets(WindowInsets.Type.ime()).bottom)
            } else {
                top = insets.systemWindowInsetTop
                bottom = insets.stableInsetBottom
                bottomWithKeyboard = insets.systemWindowInsetBottom
            }
            home.setPadding(home.paddingLeft, top, home.paddingRight, bottom)
            clock.setPadding(0, top, 0, bottom)
            drawer.setPadding(drawer.paddingLeft, top, drawer.paddingRight, bottomWithKeyboard)
            index.setPadding(0, top + dp(12), 0, bottom + dp(12))
            insets
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setUpHome() {
        // Özellik sayfaları: saat, tarih, hava durumu, kurlar
        val strip = findViewById<LinearLayout>(R.id.pages)
        pages += ClockCoverView(this, null).apply { compact = true }
        pages += FeaturePageView(this, FeaturePageView.TYPE_DATE, feeds)
        pages += FeaturePageView(this, FeaturePageView.TYPE_WEATHER, feeds)
        pages += FeaturePageView(this, FeaturePageView.TYPE_RATES, feeds)
        for (page in pages) strip.addView(page, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT))
        dots.count = pages.size
        carousel.showPage(prefs.carouselPage)
        dots.selected = carousel.page
        carousel.onPageChanged = { page ->
            prefs.carouselPage = page
            dots.selected = page
            refreshFeeds()
        }
        carousel.onTap = { page ->
            when (page) {
                PAGE_CLOCK -> openSystemApp(Intent(AlarmClock.ACTION_SHOW_ALARMS))
                PAGE_DATE -> openSystemApp(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
                PAGE_WEATHER -> onWeatherTap()
                PAGE_RATES -> refreshFeeds(force = true)
            }
        }
        carousel.onLongPress = { showHomeMenu() }

        clock.onDoubleTap = { showHome() }

        dateView.setOnClickListener {
            openSystemApp(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR))
        }

        // Ana sayfanın boş alanı: basılı tut -> menü.
        val homeGestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true

            override fun onLongPress(e: MotionEvent) {
                home.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                showHomeMenu()
            }
        })
        home.setOnTouchListener { _, event ->
            homeGestures.onTouchEvent(event)
            true
        }

        // Ana sayfada yukarı kaydırma bütün uygulamaları, aşağı kaydırma son kullanılanları açar.
        // Saat ekranında yalnızca yukarı kaydırma (kilit açma), listede en üstteyken aşağı kaydırma (kapatma) çalışır.
        root.shouldHandle = { up ->
            when {
                drawerOpen -> !up && !list.canScrollVertically(-1)
                coverShown -> up
                else -> true
            }
        }
        root.onSwipeUp = { if (coverShown) showHome() else openDrawer(prefs.keyboardOnOpen) }
        root.onSwipeDown = { if (drawerOpen) closeDrawer() else openRecents() }

        index.onSection = { section ->
            if (!drawerOpen) openDrawer(withKeyboard = false)
            if (search.text.isNotEmpty()) search.setText("")
            sectionStart[section]?.let(list::setSelection)
        }
    }

    private fun setUpDrawer() {
        list.adapter = adapter
        list.setOnItemClickListener { _, view, position, _ ->
            shownApps.getOrNull(position)?.let { launch(it, view) }
        }
        list.setOnItemLongClickListener { _, _, position, _ ->
            shownApps.getOrNull(position)?.let(::showAppMenu)
            true
        }

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = applyFilter()
        })
        search.setOnEditorActionListener { _, actionId, _ ->
            // Klavyedeki "Git" tuşu ilk sonucu açar.
            if (actionId == EditorInfo.IME_ACTION_GO && search.text.isNotBlank()) {
                shownApps.firstOrNull()?.let { launch(it, null) }
                true
            } else {
                false
            }
        }
    }

    private fun setUpBack() {
        if (Build.VERSION.SDK_INT < 33) return
        // Launcher'da geri tuşu hiçbir zaman ekranı kapatmaz; yalnızca listeyi kapatır.
        val callback = OnBackInvokedCallback { handleBack() }
        onBackInvokedDispatcher.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        backCallback = callback
    }

    // endregion

    // region Uygulama verisi

    private fun scheduleReload() {
        root.removeCallbacks(reloadRunnable)
        root.postDelayed(reloadRunnable, 300)
    }

    private fun loadApps() {
        repository.load(
            iconMode = prefs.iconMode,
            iconSize = dp(36),
            tint = getColor(R.color.cream),
            iconPackPackage = prefs.iconPack,
            onList = { apps ->
                // Yeniden yüklemede ikonlar hazır olana kadar eskileri göster.
                val previous = allApps.associateBy { it.key }
                for (app in apps) app.icon = previous[app.key]?.icon
                allApps = apps
                if (!prefs.favoritesInitialized) prefs.favorites = defaultFavorites(apps)
                rebuild()
            },
            onIcons = {
                renderFavorites()
                adapter.notifyDataSetChanged()
            },
        )
    }

    /** Gizli listesi, bölümler, filtre ve favorileri baştan hesaplar. */
    private fun rebuild() {
        val hidden = prefs.hidden
        visibleApps = allApps.filter { it.key !in hidden }

        val starts = LinkedHashMap<String, Int>()
        visibleApps.forEachIndexed { i, app -> if (app.section !in starts) starts[app.section] = i }
        sectionStart = starts
        index.sections = starts.keys.toList()

        applyFilter()
        renderFavorites()
    }

    private fun applyFilter() {
        if (recentsMode) {
            shownApps = recentApps()
            adapter.notifyDataSetChanged()
            updateIndexVisibility()
            return
        }
        val query = normalize(search.text.toString().trim())
        shownApps = if (query.isEmpty()) {
            visibleApps
        } else {
            // Önce adı sorguyla başlayanlar, sonra bir kelimesi başlayanlar, sonra içerenler.
            visibleApps.filter { it.searchKey.contains(query) }.sortedBy {
                when {
                    it.searchKey.startsWith(query) -> 0
                    it.searchKey.contains(" $query") -> 1
                    else -> 2
                }
            }
        }
        adapter.notifyDataSetChanged()
        updateIndexVisibility()
    }

    /**
     * Harf şeridi saat ekranında ve arama yapılırken gizlenir.
     * Ana sayfada tek bir butona iner, uygulama listesinde harfler hep görünür.
     */
    private fun updateIndexVisibility() {
        // Liste açıkken yalnızca bütün uygulamalar gösteriliyorsa ve arama boşsa harfler anlamlıdır.
        val show = !coverShown && (!drawerOpen || (!recentsMode && search.text.isBlank()))
        index.visibility = if (show) View.VISIBLE else View.INVISIBLE
        index.collapsed = !drawerOpen
    }

    /** İlk açılışta telefon, mesaj, tarayıcı, kamera, mağaza ve ayarları favori yapar. */
    @Suppress("DEPRECATION")
    private fun defaultFavorites(apps: List<AppEntry>): List<String> {
        val probes = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
            Intent(Settings.ACTION_SETTINGS),
        )
        val packages = probes.mapNotNull { probe ->
            try {
                packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            } catch (e: Exception) {
                null
            }
        }.filter { it != "android" }.toMutableList()
        packages.add(packages.size.coerceAtMost(4), "com.android.vending")

        val me = Process.myUserHandle()
        return packages.distinct()
            .mapNotNull { pkg -> apps.firstOrNull { it.user == me && it.component.packageName == pkg }?.key }
            .take(Prefs.MAX_FAVORITES)
    }

    // endregion

    // region Görünüm

    private fun renderFavorites() {
        favoritesView.removeAllViews()
        val byKey = allApps.associateBy { it.key }
        val apps = prefs.favorites.mapNotNull { byKey[it] }

        if (apps.isEmpty()) {
            if (allApps.isEmpty()) return
            val hint = TextView(this).apply {
                typeface = Fonts.regular(this@MainActivity)
                setText(R.string.favorites_hint)
                setTextColor(getColor(R.color.cream_dim))
                textSize = 14f
                setPadding(dp(12), dp(16), dp(12), dp(16))
            }
            favoritesView.addView(hint)
            return
        }

        for (app in apps) {
            val row = layoutInflater.inflate(R.layout.item_favorite, favoritesView, false)
            row.setBackgroundResource(R.drawable.row_bg)
            bindRow(row, app)
            row.setOnClickListener { launch(app, it) }
            row.setOnLongClickListener {
                showAppMenu(app)
                true
            }
            favoritesView.addView(row)
        }
    }

    /**
     * Sağdaki yuvarlak butonu yerleştirir: dikeyde ilk favori satırının ortası,
     * yatayda noktalı barın ortası. Böylece ikisi aynı eksende alt alta durur.
     */
    private fun alignIndexButton() {
        val first = favoritesView.getChildAt(0)
        if (first == null || first.height == 0 || dots.width == 0) {
            index.setButtonCenter(null, null)
            return
        }
        // Düzen koordinatları kullanılır; geçiş animasyonlarındaki kaymalar hesaba katılmaz.
        val rect = Rect()
        first.getDrawingRect(rect)
        root.offsetDescendantRectToMyCoords(first, rect)
        val centerY = rect.exactCenterY() - index.top
        dots.getDrawingRect(rect)
        root.offsetDescendantRectToMyCoords(dots, rect)
        val centerX = rect.exactCenterX() - index.left
        index.setButtonCenter(centerX, centerY)
    }

    private fun bindRow(row: View, app: AppEntry) {
        val label = row.findViewById<TextView>(R.id.label)
        label.typeface = Fonts.light(this)
        label.text = app.label
        val icon = row.findViewById<ImageView>(R.id.icon)
        if (prefs.iconMode == IconStyler.NONE) {
            icon.visibility = View.GONE
        } else {
            icon.visibility = View.VISIBLE
            icon.setImageBitmap(app.icon)
        }
    }

    private inner class AppAdapter : BaseAdapter() {
        override fun getCount() = shownApps.size
        override fun getItem(position: Int) = shownApps[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val row = convertView ?: layoutInflater.inflate(R.layout.item_app, parent, false)
            bindRow(row, shownApps[position])
            return row
        }
    }

    private fun refreshClock() {
        for (page in pages) page.invalidate()
        val locale = Locale.getDefault()
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEE d MMM")
        val date = SimpleDateFormat(pattern, locale).format(Date())
        dateView.text = if (battery >= 0) {
            "$date   ·   ${getString(R.string.percent_fmt, battery)}"
        } else {
            date
        }
    }

    private fun updateBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val percent = level * 100 / scale
        if (percent == battery) return
        battery = percent
        clock.battery = percent
        refreshClock()
    }

    /**
     * Hava durumunu (30 dakikadan eskiyse) ve kurları (kurlar sayfası açıksa ve 1 dakikadan
     * eskiyse) yeniler. [force] ikisini de hemen yeniler.
     */
    private fun refreshFeeds(force: Boolean = false) {
        val weatherPage = pages[PAGE_WEATHER]
        val ratesPage = pages[PAGE_RATES]
        feeds.refreshWeather(force) { weatherPage.invalidate() }
        if (force || carousel.page == PAGE_RATES || feeds.rates.isEmpty()) {
            feeds.refreshRates(force) { ratesPage.invalidate() }
        }
        // "Yükleniyor" durumunu hemen göster.
        weatherPage.invalidate()
    }

    private fun onWeatherTap() {
        if (prefs.weatherAuto && !feeds.hasLocationPermission()) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), REQUEST_LOCATION)
        } else {
            showWeatherMenu()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_LOCATION) refreshFeeds(force = true)
    }

    private fun dimAlpha() = Prefs.DIM_ALPHAS[prefs.dim]

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // endregion

    // region Ekranlar: saat kapağı, ana sayfa, uygulama listesi

    /** Arka plan karartmasının o anki ekrana göre olması gereken değeri. */
    private fun targetScrim() = when {
        coverShown -> max(dimAlpha(), COVER_DIM)
        drawerOpen -> max(dimAlpha(), DRAWER_DIM)
        else -> dimAlpha()
    }

    /** [coverShown] ve [drawerOpen] durumuna göre doğru ekranı gösterir, diğerlerini gizler. */
    private fun applyScreen(animate: Boolean) {
        val shift = dp(24).toFloat()
        fade(cover, coverShown, animate, View.GONE, scale = 1.06f)
        fade(home, !coverShown && !drawerOpen, animate, View.INVISIBLE, shift = if (drawerOpen) 0f else shift)
        fade(drawer, !coverShown && drawerOpen, animate, View.GONE, shift = shift)

        scrim.animate().cancel()
        if (animate) scrim.animate().alpha(targetScrim()).setDuration(220) else scrim.alpha = targetScrim()
        updateIndexVisibility()
        updateLockScreenFace()
        // Saat ekranı ve uygulama listesi duvar kağıdını örter; video o sırada beklesin.
        VideoWallpaperService.setObscured(coverShown || drawerOpen)
        lockBackdrop.setActive(coverShown && started)
        updateStatusBar()
    }

    /**
     * Saat ekranında üstteki durum çubuğu (saat, Wi-Fi, pil işaretleri) gizlenir; ekranda yalnızca
     * Sade'nin saati kalır. Üst kenardan aşağı çekince çubuk geçici olarak geri gelir.
     */
    @Suppress("DEPRECATION")
    private fun updateStatusBar() {
        if (Build.VERSION.SDK_INT >= 30) {
            val controller = window.insetsController ?: return
            if (coverShown) {
                controller.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsets.Type.statusBars())
            } else {
                controller.show(WindowInsets.Type.statusBars())
            }
        } else {
            val base = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            val hide = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            window.decorView.systemUiVisibility = if (coverShown) base or hide else base
        }
    }

    /**
     * Saat görünürken etkinlik kilit ekranının üstünde gösterilir. Ana sayfa ve liste
     * için bu izin kapatılır; böylece kilitli telefonda uygulamalar hiçbir zaman görünmez.
     */
    @Suppress("DEPRECATION")
    private fun updateLockScreenFace() {
        val overLockScreen = coverShown && prefs.coverEnabled
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(overLockScreen)
        } else if (overLockScreen) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }

        val locked = keyguard.isKeyguardLocked
        clock.hint = when {
            !coverShown || prefs.coverHintDone -> null
            locked -> getString(R.string.cover_hint_locked)
            else -> getString(R.string.cover_hint)
        }
    }

    private fun fade(view: View, show: Boolean, animate: Boolean, hidden: Int, shift: Float = 0f, scale: Float = 1f) {
        view.animate().cancel()
        if (show) {
            if (view.visibility != View.VISIBLE) {
                view.visibility = View.VISIBLE
                view.alpha = 0f
                view.translationY = shift
                view.scaleX = scale
                view.scaleY = scale
            }
            if (animate) {
                view.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(240).withEndAction(null)
            } else {
                view.alpha = 1f
                view.translationY = 0f
                view.scaleX = 1f
                view.scaleY = 1f
            }
        } else if (view.visibility == View.VISIBLE) {
            if (animate) {
                view.animate().alpha(0f).translationY(shift).scaleX(scale).scaleY(scale).setDuration(150)
                    .withEndAction { view.visibility = hidden }
            } else {
                view.visibility = hidden
                view.alpha = 0f
            }
        }
    }

    private fun showCover(animate: Boolean = true) {
        if (!prefs.coverEnabled || coverShown) return
        resetDrawer()
        coverShown = true
        applyScreen(animate)
    }

    /**
     * Saatten ana sayfaya geçer. Telefon kilitliyse önce sistemin kilit açma ekranı
     * (desen/PIN) istenir; ana sayfa ancak kilit açılınca gösterilir.
     * [unlocked] yalnızca sistem kilidin açıldığını bildirdiğinde true verilir.
     */
    private fun showHome(animate: Boolean = true, unlocked: Boolean = false) {
        if (!coverShown) return
        if (!unlocked && keyguard.isKeyguardLocked) {
            sawLocked = true
            keyguard.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    root.post { showHome(unlocked = true) }
                }
            })
            return
        }
        coverShown = false
        prefs.coverHintDone = true
        applyScreen(animate)
    }

    private fun openDrawer(withKeyboard: Boolean) {
        if (drawerOpen || coverShown) return
        if (recentsMode) {
            // Bir önceki açılış son kullanılanlardı; bütün uygulamalara dön.
            recentsMode = false
            drawerTitle.visibility = View.GONE
            search.visibility = View.VISIBLE
            applyFilter()
        }
        drawerOpen = true
        list.setSelection(0)
        applyScreen(animate = true)
        if (withKeyboard) {
            search.requestFocus()
            inputMethods.showSoftInput(search, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    /** Listeyi son kullanılan uygulamalarla açar; erişim izni yoksa önce onu ister. */
    private fun openRecents() {
        if (drawerOpen || coverShown) return
        if (!hasUsageAccess()) {
            activeDialog = AlertDialog.Builder(this)
                .setTitle(R.string.recents_title)
                .setMessage(R.string.usage_access_message)
                .setPositiveButton(R.string.usage_access_open) { _, _ ->
                    openSystemApp(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            return
        }
        recentsMode = true
        drawerTitle.visibility = View.VISIBLE
        search.visibility = View.GONE
        drawerOpen = true
        applyFilter()
        list.setSelection(0)
        applyScreen(animate = true)
    }

    private fun hasUsageAccess(): Boolean {
        val appOps = getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Son günlerde açılan uygulamalar, en son kullanılan en üstte. Gizli uygulamalar listelenmez. */
    private fun recentApps(): List<AppEntry> {
        val usage = getSystemService(UsageStatsManager::class.java)
        val now = System.currentTimeMillis()
        val stats = try {
            usage.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - RECENTS_WINDOW_MS, now)
        } catch (e: Exception) {
            null
        } ?: return emptyList()

        val lastUsed = HashMap<String, Long>()
        for (stat in stats) {
            // Hiç öne gelmemiş (yalnızca arka planda çalışmış) paketleri sayma.
            if (stat.lastTimeUsed <= 0 || stat.totalTimeInForeground <= 0) continue
            lastUsed.merge(stat.packageName, stat.lastTimeUsed, ::maxOf)
        }

        val me = Process.myUserHandle()
        val byPackage = HashMap<String, AppEntry>()
        for (app in visibleApps) if (app.user == me) byPackage.putIfAbsent(app.component.packageName, app)
        return lastUsed.entries
            .sortedByDescending { it.value }
            .mapNotNull { byPackage[it.key] }
            .take(MAX_RECENTS)
    }

    private fun closeDrawer(animate: Boolean = true) {
        if (!drawerOpen) return
        resetDrawer()
        applyScreen(animate)
    }

    /** Listeyi kapalı duruma getirir: klavyeyi indirir, aramayı temizler. Görünümü değiştirmez. */
    private fun resetDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        inputMethods.hideSoftInputFromWindow(search.windowToken, 0)
        search.clearFocus()
        if (search.text.isNotEmpty()) search.setText("")
    }

    // endregion

    // region Eylemler

    private fun launch(app: AppEntry, source: View?) {
        try {
            val bounds = source?.let {
                val location = IntArray(2)
                it.getLocationOnScreen(location)
                Rect(location[0], location[1], location[0] + it.width, location[1] + it.height)
            }
            launcherApps.startMainActivity(app.component, app.user, bounds, null)
        } catch (e: Exception) {
            toast(getString(R.string.cant_open))
        }
    }

    private fun openSystemApp(intent: Intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            // Cihazda uygun uygulama yoksa sessizce geç.
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    // endregion

    // region Menüler

    private fun showMenu(title: CharSequence, items: List<Pair<String, () -> Unit>>) {
        activeDialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(items.map { it.first }.toTypedArray()) { _, which -> items[which].second() }
            .show()
    }

    private fun showAppMenu(app: AppEntry) {
        root.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
        val favorites = prefs.favorites
        val position = favorites.indexOf(app.key)
        val items = ArrayList<Pair<String, () -> Unit>>()

        if (position < 0) {
            items += getString(R.string.app_add_favorite) to {
                // Artık kurulu olmayan uygulamaların kayıtlarını temizleyip öyle say.
                val installed = allApps.mapTo(HashSet()) { it.key }
                val current = prefs.favorites.filter { it in installed }
                if (current.size >= Prefs.MAX_FAVORITES) {
                    toast(getString(R.string.favorites_full, Prefs.MAX_FAVORITES))
                } else {
                    prefs.favorites = current + app.key
                    renderFavorites()
                }
            }
        } else {
            items += getString(R.string.app_remove_favorite) to {
                prefs.favorites = prefs.favorites - app.key
                renderFavorites()
            }
            if (position > 0) items += getString(R.string.app_move_up) to { moveFavorite(app.key, -1) }
            if (position < favorites.lastIndex) items += getString(R.string.app_move_down) to { moveFavorite(app.key, 1) }
        }

        items += getString(R.string.app_hide) to {
            prefs.hidden = prefs.hidden + app.key
            prefs.favorites = prefs.favorites - app.key
            rebuild()
        }
        items += getString(R.string.app_info) to {
            try {
                launcherApps.startAppDetailsActivity(app.component, app.user, null, null)
            } catch (e: Exception) {
                toast(getString(R.string.cant_open))
            }
        }
        items += getString(R.string.app_uninstall) to {
            val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.component.packageName}"))
                .putExtra(Intent.EXTRA_USER, app.user)
            openSystemApp(intent)
        }

        showMenu(app.label, items)
    }

    private fun moveFavorite(key: String, delta: Int) {
        val favorites = prefs.favorites.toMutableList()
        val from = favorites.indexOf(key)
        val to = from + delta
        if (from < 0 || to !in favorites.indices) return
        favorites[from] = favorites[to]
        favorites[to] = key
        prefs.favorites = favorites
        renderFavorites()
    }

    private fun showHomeMenu() {
        val keyboardLabel = if (prefs.keyboardOnOpen) R.string.menu_keyboard_on else R.string.menu_keyboard_off
        val coverLabel = if (prefs.coverEnabled) R.string.menu_cover_on else R.string.menu_cover_off
        val items = ArrayList<Pair<String, () -> Unit>>()

        items += getString(R.string.menu_wallpaper) to { showWallpaperMenu() }
        items += getString(R.string.menu_lock_wallpaper) to { showLockWallpaperMenu() }
        items += getString(R.string.menu_dim) to { showDimMenu() }
        items += getString(R.string.menu_weather_place) to { showWeatherMenu() }
        items += getString(R.string.menu_font) to { showFontMenu() }
        items += getString(R.string.menu_icons) to { showIconMenu() }
        items += getString(R.string.menu_icon_pack) to { showIconPackMenu() }
        items += getString(keyboardLabel) to { prefs.keyboardOnOpen = !prefs.keyboardOnOpen }
        items += getString(coverLabel) to { toggleCover() }
        items += getString(R.string.menu_hidden) to { showHiddenMenu() }
        items += getString(R.string.menu_default_launcher) to { openSystemApp(Intent(Settings.ACTION_HOME_SETTINGS)) }
        items += getString(R.string.menu_about) to { showAbout() }

        showMenu(getString(R.string.menu_title), items)
    }

    private fun showWallpaperMenu() {
        showMenu(
            getString(R.string.menu_wallpaper),
            listOf(
                getString(R.string.wallpaper_flame_video) to { setVideoWallpaper(Prefs.VIDEO_FLAME) },
                getString(R.string.wallpaper_flame) to { setPhotoWallpaper("wallpapers/flame.jpg") },
                getString(R.string.wallpaper_foam_video) to { setVideoWallpaper(Prefs.VIDEO_FOAM) },
                getString(R.string.wallpaper_ocean) to { setPhotoWallpaper("wallpapers/ocean.jpg") },
                getString(R.string.wallpaper_black) to { setBlackWallpaper() },
                getString(R.string.wallpaper_choose) to { chooseOtherWallpaper() },
            ),
        )
    }

    /**
     * Sistemin duvar kağıdı seçicisini açar. Dönüşte duvar kağıdı gerçekten değişmişse ve karartma
     * "tam siyah" ise [lightenDimIfWallpaperChanged] karartmayı hafifletir; yoksa yeni duvar kağıdı
     * hiç görünmezdi.
     */
    private fun chooseOtherWallpaper() {
        wallpaperIdBeforeChooser = homeWallpaperId()
        openSystemApp(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), null))
    }

    private fun homeWallpaperId() = try {
        getSystemService(WallpaperManager::class.java).getWallpaperId(WallpaperManager.FLAG_SYSTEM)
    } catch (e: Exception) {
        NO_WALLPAPER_ID
    }

    private fun lightenDimIfWallpaperChanged() {
        val before = wallpaperIdBeforeChooser
        if (before == NO_WALLPAPER_ID) return
        wallpaperIdBeforeChooser = NO_WALLPAPER_ID
        val now = homeWallpaperId()
        if (now != NO_WALLPAPER_ID && now != before && prefs.dim == Prefs.DIM_ALPHAS.lastIndex) {
            prefs.dim = 0
            scrim.animate().alpha(targetScrim()).setDuration(300)
        }
    }

    /**
     * Seçilen videoyu ana ekranın canlı duvar kağıdı yapar. Sade'nin canlı duvar kağıdı zaten
     * kuruluysa yalnızca videoyu değiştirir; değilse sistemin önizleme ekranını açar, çünkü
     * canlı duvar kağıdını bir uygulama kendi başına ayarlayamaz ve son onayı kullanıcı verir.
     */
    private fun setVideoWallpaper(video: String) {
        prefs.homeVideo = video
        prefs.dim = 0
        scrim.animate().alpha(targetScrim()).setDuration(300)

        val service = ComponentName(this, VideoWallpaperService::class.java)
        if (getSystemService(WallpaperManager::class.java).wallpaperInfo?.component == service) {
            VideoWallpaperService.reload()
            toast(getString(R.string.wallpaper_done))
            return
        }
        // Önizleme kendi görevinde ve geçmişe yazılmadan açılır. Aksi halde Sade'nin görev yığınında
        // kalıp launcher yeniden başladığında ana sayfanın yerine öne çıkabiliyor.
        val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, service)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_NO_HISTORY or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            )
        try {
            startActivity(preview)
        } catch (e: Exception) {
            openSystemApp(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
        }
    }

    /**
     * Sade ile gelen bir fotoğrafı ana ekran duvar kağıdı yapar ve fotoğraf görünsün diye
     * karartmayı en hafif seviyeye alır. Kilit ekranına dokunmaz. Kaynaklar: CREDITS.md
     */
    private fun setPhotoWallpaper(asset: String) {
        Thread {
            val ok = try {
                assets.open(asset).use { stream ->
                    getSystemService(WallpaperManager::class.java)
                        .setStream(stream, null, true, WallpaperManager.FLAG_SYSTEM)
                }
                true
            } catch (e: Exception) {
                false
            }
            runOnUiThread {
                if (ok) {
                    prefs.dim = 0
                    scrim.animate().alpha(targetScrim()).setDuration(300)
                }
                toast(getString(if (ok) R.string.wallpaper_done else R.string.wallpaper_failed))
            }
        }.start()
    }

    /** Ana ekran duvar kağıdını düz siyah yapar. Kilit ekranına dokunmaz. */
    private fun setBlackWallpaper() {
        Thread {
            val ok = setSolidBlack(WallpaperManager.FLAG_SYSTEM)
            runOnUiThread { toast(getString(if (ok) R.string.wallpaper_done else R.string.wallpaper_failed)) }
        }.start()
    }

    private fun setSolidBlack(which: Int): Boolean = try {
        val metrics = resources.displayMetrics
        val black = Bitmap.createBitmap(metrics.widthPixels, metrics.heightPixels, Bitmap.Config.RGB_565)
        black.eraseColor(Color.BLACK)
        getSystemService(WallpaperManager::class.java).setBitmap(black, null, true, which)
        black.recycle()
        true
    } catch (e: Exception) {
        false
    }

    /**
     * Kilit ekranı için, ana ekrandan bağımsız duvar kağıdı seçimi. Seçim Sade'nin saat
     * ekranının arkasında gösterilir. Sade'nin öne geçemediği durumlarda görünen sistemin kendi
     * kilit ekranı da uyumlu olsun diye oraya aynı görselin sabit hali konur (sistem kilit
     * ekranında video oynatılamaz).
     */
    private fun showLockWallpaperMenu() {
        // Video yalnızca Sade'nin saat ekranının arkasında oynayabilir; o kapalıyken önerilmez.
        val choices = listOf(
            Prefs.LOCK_NONE to R.string.lock_none,
            Prefs.LOCK_FLAME_VIDEO to R.string.wallpaper_flame_video,
            Prefs.LOCK_FLAME to R.string.wallpaper_flame,
            Prefs.LOCK_FOAM_VIDEO to R.string.wallpaper_foam_video,
            Prefs.LOCK_OCEAN to R.string.wallpaper_ocean,
        ).filter { prefs.coverEnabled || (it.first != Prefs.LOCK_FLAME_VIDEO && it.first != Prefs.LOCK_FOAM_VIDEO) }
        val checked = choices.indexOfFirst { it.first == prefs.lockWallpaper }.coerceAtLeast(0)
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.menu_lock_wallpaper)
            .setSingleChoiceItems(choices.map { getString(it.second) }.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                val choice = choices[which].first
                prefs.lockWallpaper = choice
                lockBackdrop.setChoice(choice)
                val still = when (choice) {
                    Prefs.LOCK_FLAME, Prefs.LOCK_FLAME_VIDEO -> "wallpapers/flame.jpg"
                    Prefs.LOCK_OCEAN, Prefs.LOCK_FOAM_VIDEO -> "wallpapers/ocean.jpg"
                    else -> null
                }
                Thread {
                    val ok = if (still == null) {
                        setSolidBlack(WallpaperManager.FLAG_LOCK)
                    } else {
                        try {
                            assets.open(still).use {
                                getSystemService(WallpaperManager::class.java)
                                    .setStream(it, null, true, WallpaperManager.FLAG_LOCK)
                            }
                            true
                        } catch (e: Exception) {
                            false
                        }
                    }
                    runOnUiThread { toast(getString(if (ok) R.string.wallpaper_done else R.string.wallpaper_failed)) }
                }.start()
            }
            .show()
    }

    /**
     * Kilit ekranı saati deneyseldir: yalnızca ekran Sade öndeyken kapandığında görünür.
     * Açılırken bu sınır bir kez anlatılır; kapatmak onay istemez.
     */
    private fun toggleCover() {
        if (prefs.coverEnabled) {
            prefs.coverEnabled = false
            return
        }
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.cover_experimental_title)
            .setMessage(R.string.cover_experimental_message)
            .setPositiveButton(R.string.action_enable) { _, _ -> prefs.coverEnabled = true }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** İlk açılışta bir kez: nasıl kullanılır ve varsayılan launcher nasıl yapılır. */
    private fun showWelcome() {
        if (isFinishing || isDestroyed || activeDialog?.isShowing == true) return
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.welcome_title)
            .setMessage(R.string.welcome_message)
            .setPositiveButton(R.string.menu_default_launcher) { _, _ ->
                openSystemApp(Intent(Settings.ACTION_HOME_SETTINGS))
            }
            .setNegativeButton(R.string.action_later, null)
            .setOnDismissListener { prefs.welcomeDone = true }
            .show()
    }

    private fun showAbout() {
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        activeDialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.about_title, version))
            .setMessage(R.string.about_message)
            .setPositiveButton(R.string.about_site) { _, _ ->
                openSystemApp(Intent(Intent.ACTION_VIEW, Uri.parse(SITE_URL)))
            }
            .setNeutralButton(R.string.about_licenses) { _, _ -> showLicenses() }
            .setNegativeButton(R.string.action_close, null)
            .show()
    }

    /** Uygulamayla birlikte dağıtılan yazı tiplerinin lisans metinleri (assets/licenses). */
    private fun showLicenses() {
        val text = try {
            (assets.list("licenses") ?: emptyArray()).sorted().joinToString("\n\n────────\n\n") { name ->
                assets.open("licenses/$name").bufferedReader().use { it.readText().trim() }
            }
        } catch (e: Exception) {
            ""
        }
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.about_licenses)
            .setMessage(getString(R.string.licenses_intro) + "\n\n" + text)
            .setPositiveButton(R.string.action_close, null)
            .show()
    }

    private fun showDimMenu() {
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.menu_dim)
            .setSingleChoiceItems(resources.getStringArray(R.array.dim_levels), prefs.dim) { dialog, which ->
                prefs.dim = which
                scrim.animate().alpha(targetScrim()).setDuration(200)
                dialog.dismiss()
            }
            .show()
    }

    private fun showIconMenu() {
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.menu_icons)
            .setSingleChoiceItems(resources.getStringArray(R.array.icon_modes), prefs.iconMode) { dialog, which ->
                if (which != prefs.iconMode) {
                    prefs.iconMode = which
                    for (app in allApps) app.icon = null
                    renderFavorites()
                    adapter.notifyDataSetChanged()
                    loadApps()
                }
                dialog.dismiss()
            }
            .show()
    }

    private fun showWeatherMenu() {
        showMenu(
            getString(R.string.menu_weather_place),
            listOf(
                getString(R.string.weather_use_current) to {
                    prefs.weatherAuto = true
                    feeds.forgetWeather()
                    if (feeds.hasLocationPermission()) refreshFeeds(force = true) else onWeatherTap()
                },
                getString(R.string.weather_search) to { showCitySearch() },
                getString(R.string.weather_source) to {
                    openSystemApp(Intent(Intent.ACTION_VIEW, Uri.parse(WEATHER_SOURCE_URL)))
                },
            ),
        )
    }

    /** Şehir adı sorar, sonuçları listeler; seçilen yer hava durumu konumu olur. */
    private fun showCitySearch() {
        val input = EditText(this).apply {
            setHint(R.string.weather_search_hint)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEARCH
        }
        val container = android.widget.FrameLayout(this).apply {
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(input)
        }
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.weather_search)
            .setView(container)
            .setPositiveButton(R.string.search_action) { _, _ ->
                val query = input.text.toString().trim()
                if (query.isNotEmpty()) feeds.searchPlaces(query, ::showCityResults)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showCityResults(places: List<Place>?) {
        if (isFinishing || isDestroyed) return
        if (places == null) {
            toast(getString(R.string.network_error))
            return
        }
        if (places.isEmpty()) {
            toast(getString(R.string.weather_not_found))
            return
        }
        val labels = places.map { if (it.region.isEmpty()) it.name else "${it.name}  ·  ${it.region}" }
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.menu_weather_place)
            .setItems(labels.toTypedArray()) { _, which ->
                val place = places[which]
                prefs.weatherAuto = false
                prefs.weatherName = place.name
                prefs.weatherLat = place.lat
                prefs.weatherLon = place.lon
                feeds.forgetWeather()
                refreshFeeds(force = true)
            }
            .show()
    }

    private fun showFontMenu() {
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.menu_font)
            .setSingleChoiceItems(resources.getStringArray(R.array.fonts), prefs.font) { dialog, which ->
                dialog.dismiss()
                if (which != prefs.font) {
                    prefs.font = which
                    // Bütün metinler yeni yazı tipiyle baştan kurulsun.
                    recreate()
                }
            }
            .show()
    }

    private fun showIconPackMenu() {
        val packs = IconPack.installed(this)
        val labels = ArrayList<String>()
        labels += getString(R.string.icon_pack_none)
        packs.mapTo(labels) { it.label }
        labels += getString(R.string.icon_pack_find)

        val current = prefs.iconPack
        val checked = packs.indexOfFirst { it.packageName == current } + 1
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.menu_icon_pack)
            .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                if (which == labels.lastIndex) {
                    // Play Store'da ikon paketi araması; kurulan paket bu listede kendiliğinden görünür.
                    openSystemApp(Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=line%20icon%20pack&c=apps")))
                    return@setSingleChoiceItems
                }
                val selected = packs.getOrNull(which - 1)?.packageName
                if (selected != prefs.iconPack) {
                    prefs.iconPack = selected
                    // Tek renk modunda çizgi ikonlar da krem tonuna boyanır; metin modunda ikon görünmez.
                    if (selected != null && prefs.iconMode == IconStyler.NONE) prefs.iconMode = IconStyler.MONO
                    for (app in allApps) app.icon = null
                    renderFavorites()
                    adapter.notifyDataSetChanged()
                    loadApps()
                }
            }
            .show()
    }

    private fun showHiddenMenu() {
        val hidden = prefs.hidden
        val apps = allApps.filter { it.key in hidden }
        if (apps.isEmpty()) {
            toast(getString(R.string.hidden_none))
            return
        }
        activeDialog = AlertDialog.Builder(this)
            .setTitle(R.string.hidden_title)
            .setItems(apps.map { it.label }.toTypedArray()) { _, which ->
                prefs.hidden = prefs.hidden - apps[which].key
                rebuild()
            }
            .show()
    }

    // endregion

    companion object {
        /** Liste açıkken arka planın en az bu kadar koyu olması okunurluğu korur. */
        const val DRAWER_DIM = 0.88f

        const val NO_WALLPAPER_ID = -1

        const val SITE_URL = "https://mustafaiskender.com"
        const val WEATHER_SOURCE_URL = "https://open-meteo.com/"

        const val PAGE_CLOCK = 0
        const val PAGE_DATE = 1
        const val PAGE_WEATHER = 2
        const val PAGE_RATES = 3

        const val REQUEST_LOCATION = 1

        /** Launcher görünürken veri tazeleme denetiminin aralığı. */
        const val FEED_TICK_MS = 30_000L

        const val MAX_RECENTS = 12

        /** Son kullanılanlar için geriye bakılan süre: 3 gün. */
        const val RECENTS_WINDOW_MS = 3L * 24 * 60 * 60 * 1000

        /** Saat kapağı duvar kağıdını neredeyse tamamen örter. */
        const val COVER_DIM = 0.95f
    }
}
