package com.mustafaiskender.sadelite

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import org.xmlpull.v1.XmlPullParser

/**
 * Play Store'daki yaygın ikon paketlerini (ADW / Nova biçimi) okur.
 * Paket, `appfilter.xml` içinde hangi uygulamaya hangi çizimin gideceğini listeler.
 */
class IconPack private constructor(
    private val resources: Resources,
    private val packageName: String,
    /** "paket/sınıf" -> çizim adı */
    private val byComponent: Map<String, String>,
    /** paket -> çizim adı; uygulama açılış sınıfının adını değiştirdiyse yedek olarak kullanılır. */
    private val byPackage: Map<String, String>,
) {

    /** Pakette bu uygulama için ikon varsa onu, yoksa null döndürür. */
    @SuppressLint("DiscouragedApi") // Çizim adları paketin kendi dosyasından gelir; başka yolu yok.
    fun iconFor(component: ComponentName, density: Int): Drawable? {
        val name = byComponent[component.flattenToString()] ?: byPackage[component.packageName] ?: return null
        val id = resources.getIdentifier(name, "drawable", packageName)
        if (id == 0) return null
        return try {
            resources.getDrawableForDensity(id, density, null)
        } catch (e: Exception) {
            null
        }
    }

    class Info(val packageName: String, val label: String)

    companion object {
        /** Launcher'ların ikon paketlerini tanımak için kullandığı ortak işaretler. */
        private val MARKERS = listOf(
            "org.adw.launcher.THEMES",
            "com.novalauncher.THEME",
            "com.teslacoilsw.launcher.THEME",
            "com.anddoes.launcher.THEME",
            "com.gau.go.launcherex.theme",
        )

        /** Telefonda kurulu ikon paketleri, ada göre sıralı. */
        fun installed(context: Context): List<Info> {
            val pm = context.packageManager
            val found = LinkedHashMap<String, Info>()
            for (marker in MARKERS) {
                val matches = try {
                    pm.queryIntentActivities(Intent(marker), 0)
                } catch (e: Exception) {
                    emptyList()
                }
                for (match in matches) {
                    val pkg = match.activityInfo?.packageName ?: continue
                    if (pkg in found) continue
                    val label = match.activityInfo.applicationInfo.loadLabel(pm).toString()
                    found[pkg] = Info(pkg, label)
                }
            }
            return found.values.sortedBy { it.label.lowercase() }
        }

        /** Paketi okur; kurulu değilse ya da biçimi tanınmıyorsa null döndürür. */
        @SuppressLint("DiscouragedApi")
        fun load(context: Context, packageName: String): IconPack? {
            return try {
                val resources = context.packageManager.getResourcesForApplication(packageName)
                val byComponent = HashMap<String, String>()
                val byPackage = HashMap<String, String>()

                // Eşleme dosyası res/xml içinde ya da assets içinde olabilir.
                val xmlId = resources.getIdentifier("appfilter", "xml", packageName)
                if (xmlId != 0) {
                    resources.getXml(xmlId).use { read(it, byComponent, byPackage) }
                } else {
                    resources.assets.open("appfilter.xml").use { stream ->
                        val parser = Xml.newPullParser()
                        parser.setInput(stream, "UTF-8")
                        read(parser, byComponent, byPackage)
                    }
                }
                if (byComponent.isEmpty()) null else IconPack(resources, packageName, byComponent, byPackage)
            } catch (e: Exception) {
                null
            }
        }

        private fun read(parser: XmlPullParser, byComponent: MutableMap<String, String>, byPackage: MutableMap<String, String>) {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "item") {
                    val component = parser.getAttributeValue(null, "component")
                    val drawable = parser.getAttributeValue(null, "drawable")
                    if (component != null && !drawable.isNullOrEmpty()) {
                        // Biçim: ComponentInfo{com.ornek.uygulama/com.ornek.uygulama.Main}
                        val key = component.substringAfter('{', "").substringBefore('}')
                        if ('/' in key) {
                            byComponent.putIfAbsent(key, drawable)
                            byPackage.putIfAbsent(key.substringBefore('/'), drawable)
                        }
                    }
                }
                event = parser.next()
            }
        }
    }
}
