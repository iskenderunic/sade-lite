# Katkılar ve üçüncü taraf içerikler / Credits

Sade Lite'ın **kaynak kodu** MIT lisanslıdır ([LICENSE](LICENSE)). Aşağıdaki içerikler
üçüncü taraflara aittir, kendi lisanslarıyla dağıtılır ve MIT kapsamında **değildir**.

*The MIT License covers the source code only. The items below are third-party works under
their own licenses.*

## Yazı tipleri / Fonts

Hepsi [SIL Open Font License 1.1](https://openfontlicense.org) ile dağıtılır. Lisans metinleri
[`licenses/`](licenses) klasöründe ve APK içinde (`assets/licenses/`) yer alır; uygulamada
**Hakkında → Lisanslar** altında okunabilir.

| Yazı tipi | Dosya | Lisans metni |
| --- | --- | --- |
| Outfit | `app/src/main/assets/fonts/outfit.ttf` | [OFL_outfit.txt](licenses/OFL_outfit.txt) |
| Josefin Sans | `app/src/main/assets/fonts/josefin_sans.ttf` | [OFL_josefinsans.txt](licenses/OFL_josefinsans.txt) |
| Jost | `app/src/main/assets/fonts/jost.ttf` | [OFL_jost.txt](licenses/OFL_jost.txt) |
| Montserrat | `app/src/main/assets/fonts/montserrat.ttf` | [OFL_montserrat.txt](licenses/OFL_montserrat.txt) |

## Duvar kağıtları / Wallpapers

| Dosya | Kaynak | Lisans |
| --- | --- | --- |
| `wallpapers/ocean.jpg` | Josh Withers, "Vik's Black Beach" — <https://unsplash.com/photos/76YjW4gEAsI> | [Unsplash License](https://unsplash.com/license) |
| `wallpapers/flame.jpg` | Sumit Saharkar, "Blue and purple flame" — <https://unsplash.com/photos/y2LtPzz2tds> | [Unsplash License](https://unsplash.com/license) |
| `wallpapers/foam.mp4` | `ocean.jpg` fotoğrafından ffmpeg ile üretilmiş hareketli sürüm (kırpma + yapay dalga hareketi) | Kaynak fotoğrafın lisansı |
| `wallpapers/flame.mp4` | `flame.jpg` fotoğrafından ffmpeg ile üretilmiş hareketli sürüm | Kaynak fotoğrafın lisansı |

Fotoğraflar kırpılıp yeniden boyutlandırılmıştır. Unsplash Lisansı, fotoğrafların benzer ya da
rakip bir görsel servisi oluşturmak üzere derlenmesine izin vermez; bu dosyaları yalnızca bu
uygulamanın parçası olarak kullanın, ayrıca yeniden dağıtacaksanız kaynağına gidin.

## Veri kaynakları / Data sources

Uygulama aşağıdaki herkese açık servisleri, anahtar olmadan, doğrudan kullanıcının telefonundan
çağırır. Bu depo ya da geliştirici veriyi saklamaz ve yeniden dağıtmaz.

| Veri | Servis | Koşullar |
| --- | --- | --- |
| Hava durumu | [Open-Meteo.com](https://open-meteo.com/) | Veri [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/); ücretsiz kullanım yalnızca ticari olmayan uygulamalar içindir ([koşullar](https://open-meteo.com/en/terms)). Kaynak, hava durumu sayfasında ve Hakkında ekranında belirtilir. |
| Şehir arama | Open-Meteo Geocoding API | Konum verisi [GeoNames](https://www.geonames.org/) kaynaklıdır (CC BY). |
| Döviz ve gram altın | [Trunçgil Finans](https://finans.truncgil.com/) | Yayımlanmış bir kullanım koşulu bulunamadı. |
| BTC / ETH | [Binance](https://www.binance.com/) herkese açık piyasa verisi | Anahtarsız genel uç nokta; ayrıca bir atıf koşulu bulunamadı. |

> **Uyarı:** Open-Meteo'nun ücretsiz katmanı ticari olmayan kullanım içindir. Sade Lite'ı
> reklamlı, abonelikli ya da başka bir ticari biçimde dağıtacaksanız veri kaynaklarının
> koşullarını kendiniz yeniden değerlendirin.
>
> Kurlar yalnızca bilgi amaçlıdır; gecikmeli ya da hatalı olabilir ve yatırım tavsiyesi değildir.
