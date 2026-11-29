# Gizlilik / Privacy

*Son güncelleme: 29 Kasım 2026 — Sade Lite 1.0.0*

Sade Lite'ta **hesap, reklam, analiz, izleme ya da çökme raporlama yoktur.** Geliştiriciye
hiçbir veri gönderilmez; uygulamanın bir sunucusu yoktur.

## Telefonda kalanlar

- Kurulu uygulamaların listesi, favorilerin, gizlediğin uygulamalar ve bütün ayarların.
- "Son kullanılanlar" için okunan kullanım bilgisi (yalnızca sen izin verirsen).
- Son hava durumu ve kur yanıtlarının önbelleği.

Android'in kendi yedeklemesi açıksa (Google hesabı ya da cihazdan cihaza aktarım) bu ayarlar
sistemin yedeğine dahil olabilir; bu, Android'in yaptığı bir işlemdir.

## Telefondan çıkanlar

Uygulama internete yalnızca aşağıdaki istekler için, HTTPS ile bağlanır. Her istekte, her
internet bağlantısında olduğu gibi IP adresin karşı servis tarafından görülebilir.

| Ne zaman | Nereye | Ne gönderilir |
| --- | --- | --- |
| Hava durumu sayfası | `api.open-meteo.com` | Yaklaşık konumun (2 ondalık basamağa, kabaca 1 km'ye yuvarlanmış enlem/boylam) ya da seçtiğin şehrin koordinatı |
| "Şu anki konum" seçiliyken yer adı | Telefonun kendi konum-adı servisi (Android `Geocoder`; çoğu telefonda Google) | Aynı yuvarlanmış enlem/boylam; yalnızca ilçe/şehir adını göstermek için |
| Şehir arama | `geocoding-api.open-meteo.com` | Yazdığın şehir/ilçe adı ve telefonun dili |
| Kurlar sayfası | `finans.truncgil.com` | Hiçbir kişisel veri (sabit bir adres) |
| Kurlar sayfası | `api.binance.com` | Hiçbir kişisel veri (BTCUSDT ve ETHUSDT sembolleri) |

Konum izni vermezsen ve bir şehir de seçmezsen hava durumu için hiçbir konum gönderilmez.
Bu servislerin kendi gizlilik politikaları geçerlidir.

## İzinler

| İzin | Neden |
| --- | --- |
| Bütün uygulamaları görme (`QUERY_ALL_PACKAGES`) | Ana ekran uygulaması kurulu uygulamaları listeleyebilmelidir. |
| İnternet | Hava durumu ve kurlar. |
| Yaklaşık konum (isteğe bağlı) | "Şu anki konum" için hava durumu. Reddedersen şehir seçebilirsin. |
| Kullanım erişimi (isteğe bağlı, Ayarlar'dan verilir) | "Son kullanılanlar" listesi. |
| Duvar kağıdı ayarlama | Menüden duvar kağıdı seçimi. |
| Uygulama kaldırma isteği | Uygulama menüsündeki "Kaldır"; onayı her seferinde sistem sorar. |

---

**English summary:** Sade Lite has no account, ads, analytics, tracking or crash reporting and
no server of its own. Your app list, favorites, settings and usage data stay on the phone. The
network is used only for weather (Open-Meteo: coordinates rounded to ~1 km, or the city you
picked; city-search text) and rates (Trunçgil Finans and Binance: no personal data). Location
and usage access are optional.
