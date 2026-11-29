# Sade Lite

Sade, karanlık ve hafif bir Android ana ekranı (launcher). Ücretsiz ve açık kaynaklıdır.

- **Sürüm:** 1.0.0
- **Gereken:** Android 8.0 (API 26) ve üzeri
- **Boyut:** yaklaşık 7 MB
- **Lisans:** kod [MIT](LICENSE); yazı tipleri ve görseller için bkz. [CREDITS.md](CREDITS.md)
- **İndirme ve proje sayfası:** <https://mustafaiskender.com>

*English: a minimal, dark, lightweight Android home screen. Free and open source. See the
short English section at the end.*

![Sade Lite: saat, hava durumu, kurlar ve mavi alev duvar kağıdı](docs/screenshots/00-genel.jpg)

## Özellikler

- **Ana ekran:** solda en fazla 9 favori, sade bir tarih/pil satırı, hepsi bu.
- **Dört sayfalı üst alan:** saat · tarih · hava durumu · kurlar (dolar, euro, gram altın, BTC, ETH).
- **Uygulama listesi:** yukarı kaydır; ara, harfe atla. Sağdaki A–Z dizini parmağını izleyen
  bir dalga gibi hareket eder.
- **Son kullanılanlar:** aşağı kaydır.
- **Duvar kağıtları:** okyanus köpüğü ve mavi alev, fotoğraf ya da video olarak; dört karartma düzeyi.
- **Görünüm:** dört yazı tipi, üç ikon stili (tek renk / orijinal / yalnızca metin), ikon paketi desteği.
- **Uygulama gizleme**, Türkçe ve İngilizce arayüz.
- **Deneysel:** kilit ekranı saati (aşağıda "Bilinen sınırlar").

## Ekran görüntüleri

| Saat | Tarih | Hava durumu | Kurlar |
| --- | --- | --- | --- |
| ![Saat](docs/screenshots/01-saat.jpg) | ![Tarih](docs/screenshots/02-tarih.jpg) | ![Hava durumu](docs/screenshots/03-hava-durumu.jpg) | ![Kurlar](docs/screenshots/04-kurlar.jpg) |

| Mavi alev | Ayarlar | Hakkında |
| --- | --- | --- |
| ![Mavi alev duvar kağıdı](docs/screenshots/05-mavi-alev.jpg) | ![Ayarlar menüsü](docs/screenshots/06-ayarlar.jpg) | ![Hakkında](docs/screenshots/07-hakkinda.jpg) |

## Kurulum

1. APK dosyasını <https://mustafaiskender.com> üzerinden indir.
2. Dosyayı aç. Android "bilinmeyen kaynak" uyarısı gösterirse, indirdiğin uygulama (tarayıcı ya
   da dosya yöneticisi) için **Bu kaynaktan izin ver** seçeneğini aç. Play Protect bir uyarı
   gösterebilir; uygulama mağazada olmadığı için bu beklenen bir durumdur.
3. Sade Lite'ı aç ve karşılama ekranından **Varsayılan launcher yap**'a dokun (ya da
   Ayarlar → Uygulamalar → Varsayılan uygulamalar → Ana ekran uygulaması).

Kaldırmak için önce başka bir ana ekran uygulamasını varsayılan yap, sonra Sade Lite'ı normal
bir uygulama gibi kaldır.

## Kullanım

| Hareket | Ne yapar |
| --- | --- |
| Yukarı kaydır | Bütün uygulamalar ve arama |
| Aşağı kaydır | Son kullanılanlar |
| Listede bir uygulamaya basılı tut | Favorilere ekle/çıkar, sırala, gizle, uygulama bilgisi, kaldır |
| Üst alanı yana kaydır | Saat, tarih, hava durumu, kurlar |
| Üst alana basılı tut | Ayarlar menüsü |
| Hava durumuna dokun | Konum ya da şehir seç |
| Sağdaki yuvarlak düğmeye basılı tutup sürükle | Harfe atla |

## Gizlilik

Hesap, reklam, analiz ya da izleme yoktur. Uygulama listen ve kullanım bilgilerin telefondan
çıkmaz. İnternet yalnızca hava durumu ve kurlar için kullanılır. Ayrıntılar: [PRIVACY.md](PRIVACY.md).

## Bilinen sınırlar

- **Tek cihazda denendi:** Samsung Galaxy A36. Başka marka ve Android sürümlerinde görünüm ya
  da davranış farkları olabilir; karşılaşırsan bildir.
- **Kilit ekranı saati deneyseldir** ve varsayılan olarak kapalıdır. Saat yalnızca ekran Sade
  Lite ana ekranındayken kapandığında kilit ekranında görünür; ekran başka bir uygulama
  açıkken kapanırsa telefonun kendi kilit ekranı gelir (Android arka plandaki bir uygulamanın
  öne geçmesine izin vermez).
- **Kurlar sayfası Türkiye'ye göredir** (TL karşılıkları) ve üçüncü taraf servislere bağlıdır;
  servis değişirse sayfa boş kalabilir. Değerler bilgi amaçlıdır, yatırım tavsiyesi değildir.
- **Widget, klasör ve bildirim rozeti yoktur.** Bu bilinçli bir sadelik tercihidir.
- **Otomatik güncelleme yoktur.** Yeni sürümler proje sayfasında yayımlanır.
- Video duvar kağıdı, sabit görsele göre biraz daha fazla pil kullanır.

## Kaynaktan derleme

Gerekenler: JDK 17 ve Android SDK (platform 35, build-tools).

```bash
./gradlew assembleRelease
```

APK: `app/build/outputs/apk/release/sade-lite-release.apk`

`keystore.properties` yoksa APK debug anahtarıyla imzalanır; bu yalnızca kendi cihazında
denemek içindir. Kendi anahtarınla imzalamak için [keystore.properties.example](keystore.properties.example)
dosyasındaki adımları izle. macOS'te `./build.sh` JDK/SDK yollarını ayarlar ve imzayı denetler.

Proje düz Kotlin ve Android'in kendi View sistemiyle yazılmıştır; AndroidX ya da başka bir
kütüphane bağımlılığı yoktur.

## Lisans

Kaynak kodu [MIT Lisansı](LICENSE) ile sunulur. Yazı tipleri (SIL OFL 1.1), fotoğraflar
(Unsplash Lisansı) ve veri kaynakları MIT kapsamında değildir: [CREDITS.md](CREDITS.md).

---

## English

Sade Lite ("sade" is Turkish for "plain") is a minimal dark home screen for Android 8.0+:
up to nine favorites, a four-page header (clock, date, weather, rates), a swipe-up app list
with search and a wave-style A–Z index, recent apps on swipe-down, photo/video wallpapers,
four fonts, icon styles and icon-pack support. Turkish and English UI.

No account, ads, analytics or tracking — see [PRIVACY.md](PRIVACY.md). The APK is published at
<https://mustafaiskender.com>; it is not on an app store. Build with `./gradlew assembleRelease`
(JDK 17, Android SDK 35). Code is MIT licensed; fonts, photos and data sources have their own
terms, listed in [CREDITS.md](CREDITS.md). The lock-screen clock is experimental and off by
default, and the app has so far been tested on a single device (Samsung Galaxy A36).
