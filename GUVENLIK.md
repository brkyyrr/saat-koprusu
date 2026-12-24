# Saat Köprüsü güvenli mi?

*English: [SECURITY.md](SECURITY.md)*

Bildirimlerini okuyan, mağaza dışından gelen bir uygulamadan şüphelenmen normal. Bu sayfa neyi, nasıl denediğimi, ne bulduğumu ve neyi **garanti edemediğimi** anlatır. Bana inanman gerekmesin diye her denemeyi kendin de yapabilirsin.

> **Baştan bil:** Bunlar benim yaptığım testlerdir. Uygulama bağımsız bir güvenlik firmasınca incelenmedi.

## Kısa cevap

- **Uygulama internete çıkamaz.** İnternet izni yok; bağlanmayı denediğimde Android bağlantıyı reddetti. Okuduğu bildirimi bir sunucuya gönderemez.
- **Yalnız seçtiklerin saate gider:** WhatsApp, SMS ve aramalar. Diğer uygulamaların bildirimleri içeriğine bakılmadan atlanır.
- **Doğrulama kodları saate gitmez.** Kod içeren SMS'te yalnız "doğrulama kodu içeriyor" yazar. Bu süzgeç kelimelere bakar, alışılmadık bir mesajı kaçırabilir. Bankanı **Engellenen SMS gönderenler**'e eklersen mesajı hiç gitmez.
- **Kod açık.** GitHub'ın bilgisayarı kodu baştan derler ve yayımladığım dosyayla içeriğini karşılaştırır.

## Yaptığım testler

Sonuçlar 24 Aralık 2026 tarihli 1.5.1 sürümüne aittir.

| Test | Sonuç | Kendin dene |
|---|---|---|
| **İnternete çıkma denemesi.** Uygulamanın kimliğiyle bir sunucuya bağlanmayı denedim; aynı telefonda başka bir program bağlanabiliyordu | Android reddetti: `Operation not permitted` | Aşağıdaki izin denetimi |
| **İzin denetimi.** Kurulum dosyasındaki bütün izinler ve dışarıya açık parçalar | İnternet, konum, rehber, SMS okuma, arama kaydı, kamera ve mikrofon yok. Dışarı açık 6 parça var: biri uygulamanın simgesi, kalan beşine yalnız Android'in kendisi ulaşabilir | `python araclar/denetle.py uygulama.apk` |
| **Telefonda saldırı denemesi.** Yabancı bir uygulama gibi iç ekranları açmayı, saate komut göndermeyi, hava eklentisini kullanmayı ve bozuk veriyle çökertmeyi denedim | 22 kontrolün 22'si geçti | `python araclar/telefon_testi.py` |
| **Kütüphanelerde bilinen açık.** 186 parça, Google'ın OSV veritabanıyla | Kalan açık yok | [Otomatik denetim](https://github.com/brkyyrr/saat-koprusu/actions/workflows/guvenlik.yml) |
| **Sızmış parola ve anahtar.** Gitleaks ile bütün geçmiş | Benim eklediğim kodda yok. Gadgetbridge'den gelen 39 uyarının türüne baktım: ayar adları ve herkese açık protokol sabitleri | Otomatik denetim |
| **Kod taraması.** Semgrep, 130 kural, saatle konuşan ve benim yazdığım bölümler | 9 uyarı: 6'sı aşağıda düzeltildi, 3'ü zararsız | `semgrep scan --config p/java --config p/kotlin` |
| **Yayımlanan dosya bu koddan mı çıkmış?** GitHub kodu baştan derleyip imza dışındaki bütün dosyaları karşılaştırır | Hepsi aynı | `python araclar/karsilastir.py` |
| **Birim testleri.** Kod gizleme, bildirim süzme, hava durumu ve saat protokolü | 288 test, hata yok (3'ü atlandı) | Otomatik denetim |

Otomatik denetim her değişiklikte ve her pazartesi, dosya karşılaştırması her yeni sürümde ve her pazartesi çalışır.

Semgrep'i kendin çalıştırırsan kadran dosyası uyarısını hâlâ görürsün: araç, okumadan önce eklediğim denetimi tanımıyor.

## Bulduğum ve düzelttiğim sorunlar

Hepsi 1.5 sürümünde kapandı. 1.4 ya da öncesini kullanıyorsan güncelle.

| Sorun | Ne olabilirdi | Çözüm |
|---|---|---|
| Uygulama çalışırken dört iç komut kapısı başka uygulamalara açıktı | Telefondaki kötü niyetli bir uygulama boşuna yeniden bağlanma başlatabilirdi. "Bağlan" ve "kopar" komutları ayrıca kapalı bir ayara bağlıydı. Mesaj okunamazdı | Kapılar yalnız uygulamanın kendisine açık |
| Hava bilgisi başka uygulamalardan da kabul ediliyordu | Saate uydurma hava durumu gönderilebilirdi | Yalnız aynı imzalı eklentiden alınır |
| Saatle ilk tanışmada tahmin edilebilir rastgele sayı kullanılıyordu | Yakında, Bluetooth trafiğini dinleyen birinin şifrelemeyi zayıflatma ihtimali | Güvenli rastgele sayı üreteci (`SecureRandom`) |
| Yardımcı kütüphane `guava` eskiydi (CVE-2026-102554) | Özel hazırlanmış veriyle uygulama çökebilirdi. Uygulamanın bu yolu kullandığını görmedim | 33.7.2 sürümüne geçildi |
| Kadran dosyasının açıklama bölümü dış kaynak tanımlayabiliyordu | Bozuk bir kadran dosyası okumayı şaşırtabilirdi | Böyle dosyaların açıklaması okunmaz |
| Telefonun günlüğüne uygulama adları yazılıyordu | Hata raporu paylaşırsan hangi uygulamalardan bildirim aldığın görünebilirdi | Günlük tutmayı sen açmadıkça yalnız uyarılar yazılır |

## İndirdiğin dosya gerçek mi?

Dosyaları yalnız [bu deponun sürümler sayfasından](https://github.com/brkyyrr/saat-koprusu/releases) indir. İki dosya da şu imzayı taşır:

```
SHA-256: 9b461af55d555b17f7c6b0ee33fdc2061b048803edf09266341f9bd59ad1689c
```

Bilgisayarda bakmak için: `apksigner verify --print-certs SaatKoprusu-1.5.1.apk`. Uygulamayı kurduktan sonra Android, başka imzalı bir dosyanın onu güncellemesine izin vermez.

## Garanti edemediklerim

- **Bildirim erişimi güçlü bir izindir.** Android bunu "yalnız WhatsApp" diye sınırlamaz. Süzmeyi uygulama yapar; kodu [`Kopru.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/Kopru.kt) ve [`KopruKurallari.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/KopruKurallari.kt) dosyalarındadır.
- **Hava eklentisi internete çıkar.** Yalnız Open-Meteo'ya seçtiğin şehri sorar, bildirimlerini göremez. Her internet bağlantısı gibi IP adresini karşı tarafa gösterir. İstemiyorsan kurma, diğer her şey çalışır.
- **Uygulama ve eklenti aynı imzayı taşır.** Aralarında yalnız hava bilgisi ve seçtiğin şehir gider; bunu kodda görebilirsin.
- **Saatin yazılımı Huawei'nindir.** Saatin içinde olanları denetleyemem. Bluetooth trafiğini ayrıca dinleyip çözmeyi denemedim.
- **Elinde kilidi açık telefonun olan biri** verilerine ulaşabilir. Uygulama içinden aldığın yedek dosyası saatin eşleşme anahtarını taşır; kimseyle paylaşma.
- **Gadgetbridge'in tamamını satır satır okumadım.** Tarama, bu uygulamada kullanılan bölümlere odaklandı.

## Açık bulursan

Herkese açık bir konu açma. [Buradan özel olarak bildir](https://github.com/brkyyrr/saat-koprusu/security/advisories/new). Yalnız son sürüm güvenlik güncellemesi alır.
