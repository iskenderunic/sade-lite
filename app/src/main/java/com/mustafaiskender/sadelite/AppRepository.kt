package com.mustafaiskender.sadelite

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.Executors

class AppEntry(
    val component: ComponentName,
    val user: UserHandle,
    val label: String,
    /** Favori / gizli listelerinde saklanan kalıcı kimlik. */
    val key: String,
) {
    /** Harf şeridindeki bölüm: baş harf ya da "#". */
    val section: String = label.trim().firstOrNull()
        ?.takeIf { it.isLetter() }
        ?.toString()
        ?.uppercase(Locale.getDefault())
        ?.take(1)
        ?: "#"

    val searchKey: String = normalize(label)

    @Volatile
    var icon: Bitmap? = null
}

/** Aramayı büyük/küçük harf ve aksan duyarsız yapar ("ısı" == "isi" == "İSİ"). */
fun normalize(text: String): String {
    val lowered = text.lowercase(Locale.ROOT).replace('ı', 'i')
    return Normalizer.normalize(lowered, Normalizer.Form.NFD).replace(MARKS, "")
}

private val MARKS = Regex("\\p{Mn}+")

/** Kurulu uygulamaları (iş profili dahil) arka planda yükler. */
class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var generation = 0

    /**
     * Önce etiketleri yükleyip [onList]'i, ardından ikonları çizip [onIcons]'u çağırır.
     * Ana iş parçacığından çağrılmalı; yeni bir çağrı öncekini geçersiz kılar.
     */
    fun load(
        iconMode: Int,
        iconSize: Int,
        tint: Int,
        iconPackPackage: String?,
        onList: (List<AppEntry>) -> Unit,
        onIcons: () -> Unit,
    ) {
        val gen = ++generation
        executor.execute {
            val infos = HashMap<String, LauncherActivityInfo>()
            val entries = ArrayList<AppEntry>()

            for (user in userManager.userProfiles) {
                val serial = userManager.getSerialNumberForUser(user)
                val activities = try {
                    launcherApps.getActivityList(null, user)
                } catch (e: Exception) {
                    emptyList()
                }
                for (info in activities) {
                    val component = info.componentName
                    if (component.packageName == context.packageName) continue
                    val key = "${component.flattenToShortString()}#$serial"
                    if (infos.put(key, info) != null) continue
                    val label = info.label?.toString()?.trim().orEmpty().ifEmpty { component.packageName }
                    entries.add(AppEntry(component, user, label, key))
                }
            }

            val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
            entries.sortWith { a, b -> collator.compare(a.label, b.label) }

            mainHandler.post { if (gen == generation) onList(entries) }
            if (iconMode == IconStyler.NONE) return@execute

            val density = context.resources.displayMetrics.densityDpi
            // Seçili ikon paketi; kaldırılmışsa null olur ve uygulamaların kendi ikonları kullanılır.
            val pack = iconPackPackage?.let { IconPack.load(context, it) }
            for (entry in entries) {
                if (gen != generation) return@execute
                val info = infos[entry.key] ?: continue
                try {
                    val packIcon = pack?.iconFor(entry.component, density)
                    entry.icon = if (packIcon != null) {
                        IconStyler.render(packIcon, iconSize, iconMode, tint, fromPack = true)
                    } else {
                        IconStyler.render(info.getIcon(density), iconSize, iconMode, tint)
                    }
                } catch (e: Exception) {
                    // İkonu yüklenemeyen uygulama yalnızca etiketiyle görünür.
                }
            }
            mainHandler.post { if (gen == generation) onIcons() }
        }
    }
}
