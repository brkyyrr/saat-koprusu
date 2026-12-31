# Saat Köprüsü güvenlik raporu

*English: [SECURITY.md](SECURITY.md)*

Mağaza dışından yüklenen ve bildirimlere erişen bir uygulamanın güvenliğini sorgulamanız doğaldır. Bu rapor yürütülen testleri, bulunan sorunları ve **garanti edilemeyen noktaları** açıklar. Bütün testleri kendiniz de tekrarlayabilir, sonuçları doğrulayabilirsiniz.

> **Önemli:** Testler, uygulamanın geliştiricisi tarafından yürütülmüştür. Uygulama bağımsız bir güvenlik firması tarafından incelenmemiştir.

## Özet

- **Uygulama internete bağlanamaz.** İnternet izni yoktur; test sırasında yapılan bağlantı denemesi Android tarafından reddedilmiştir. Okuduğu bildirimleri bir sunucuya gönderemez.
- **Saate yalnız seçtiğiniz bildirimler iletilir:** WhatsApp, SMS ve aramalar. İsterseniz adresini yazdığınız tek bir sitenin tarayıcı bildirimleri de eklenir; bu seçenek kapalı olarak gelir. Yine kapalı gelen **Yol tarifi** seçeneğini açarsanız Google Haritalar'ın süren yol tarifi de iletilir. Diğer bildirimler içeriğine bakılmadan atlanır.
- **Takvim yalnız siz açarsanız okunur.** 1.9 sürümünde eklenen **Takvim randevuları** seçeneği kapalı olarak gelir ve takvimi okuma iznini açtığınızda ister. Randevuların adı, saati ve yeri saate iletilir; açıklamaları ve hesabınızın e-posta adresi iletilmez. Uygulama takviminizi değiştiremez.
- **Doğrulama kodları saate iletilmez.** Kod içeren SMS'lerde yalnız "doğrulama kodu içeriyor" ifadesi gösterilir. Bu süzgeç kelimelere göre çalışır ve alışılmadık bir mesajı kaçırabilir. Bankanızı **Engellenen SMS gönderenler** listesine eklerseniz mesajları saate hiç iletilmez.
- **Kaynak kod açıktır.** GitHub, kodu baştan derleyerek yayımlanan dosyayla içeriğini karşılaştırır.

## Yürütülen testler

Sonuçlar 31 Aralık 2026 tarihli 1.9 sürümüne aittir.

| Test | Sonuç | Tekrarlamak için |
|---|---|---|
| **İnternete bağlanma denemesi.** Uygulamanın kimliğiyle bir sunucuya bağlanılmaya çalışıldı; aynı telefonda başka bir program bağlanabiliyordu | Android reddetti: `Operation not permitted` | Aşağıdaki izin denetimi |
| **İzin denetimi.** Kurulum dosyasındaki bütün izinler ve dışarıya açık bileşenler | İnternet, konum, rehber, SMS okuma, arama kaydı, kamera ve mikrofon izni yok. Takvimi okuma izni vardır ve yalnız ilgili seçenek açılırsa sorulur. Dışarıya açık 6 bileşen var: biri uygulamanın simgesi, kalan beşine yalnız Android erişebilir | `python araclar/denetle.py uygulama.apk` |
| **Telefonda saldırı denemesi.** Yetkisiz bir uygulama gibi iç ekranları açma, saate komut gönderme, hava durumu eklentisini kullanma ve bozuk veriyle uygulamayı çökertme denendi | 26 kontrolün 26'sı başarılı | `python araclar/telefon_testi.py` |
| **Kütüphanelerdeki bilinen açıklar.** 186 bileşen, Google'ın OSV veritabanıyla | Kalan açık yok | [Otomatik denetim](https://github.com/brkyyrr/saat-koprusu/actions/workflows/guvenlik.yml) |
| **Sızmış parola ve anahtarlar.** Gitleaks ile bütün geçmiş | Bu projede eklenen kodda yok. Gadgetbridge'den gelen 39 uyarının türü incelendi: ayar adları ve herkese açık protokol sabitleri | Otomatik denetim |
| **Kod taraması.** Semgrep, 130 kural; saatle iletişim kuran ve bu projede yazılan bölümler | 9 uyarı: 6'sı aşağıda giderildi, 3'ü zararsız | `semgrep scan --config p/java --config p/kotlin` |
| **Yayımlanan dosyanın kaynağı.** GitHub kodu baştan derler ve imza dışındaki bütün dosyaları karşılaştırır | Tamamı aynı | `python araclar/karsilastir.py` |
| **Birim testleri.** Kod gizleme, bildirim süzme, site eşleştirme, yol tarifi, ilaç hatırlatması, enerji puanı, haftalık özet, hava durumu, saatle kullanılan uygulamalar ve saat protokolü | 325 test, hata yok (3'ü atlandı) | Otomatik denetim |

Otomatik denetim her değişiklikte ve her pazartesi, dosya karşılaştırması her yeni sürümde ve her pazartesi çalışır.

Semgrep'i kendiniz çalıştırdığınızda kadran dosyası uyarısı görünmeye devam eder; araç, okuma öncesinde eklenen denetimi tanımamaktadır.

## Bulunan ve giderilen sorunlar

Tamamı 1.5 sürümünde giderilmiştir. 1.4 veya önceki bir sürümü kullanıyorsanız güncellemenizi öneririz.

| Sorun | Olası etki | Çözüm |
|---|---|---|
| Uygulama çalışırken dört iç komut bileşeni başka uygulamalara açıktı | Telefondaki kötü niyetli bir uygulama gereksiz yeniden bağlanma başlatabilirdi. "Bağlan" ve "kopar" komutları ayrıca kapalı bir ayara bağlıydı. Mesajlar okunamazdı | Bileşenlere yalnız uygulamanın kendisi erişebilir |
| Hava durumu bilgisi başka uygulamalardan da kabul ediliyordu | Saate gerçek olmayan hava durumu gönderilebilirdi | Yalnız aynı imzayı taşıyan eklentiden kabul edilir |
| Saatle ilk eşleşmede tahmin edilebilir rastgele sayı kullanılıyordu | Yakındaki bir kişi Bluetooth trafiğini dinleyerek şifrelemeyi zayıflatabilirdi | Güvenli rastgele sayı üreteci (`SecureRandom`) |
| Yardımcı kütüphane `guava` güncel değildi (CVE-2026-102554) | Özel hazırlanmış veriyle uygulama çökebilirdi. Uygulamanın bu yolu kullandığına rastlanmadı | 33.7.2 sürümüne geçildi |
| Kadran dosyasının açıklama bölümü dış kaynak tanımlayabiliyordu | Bozuk bir kadran dosyası okuma işlemini yanıltabilirdi | Bu tür dosyaların açıklaması okunmaz |
| Telefonun günlüğüne uygulama adları yazılıyordu | Paylaşılan bir hata raporunda hangi uygulamalardan bildirim aldığınız görünebilirdi | Günlük tutma özelliğini açmadığınız sürece yalnız uyarılar yazılır |

## İndirilen dosyanın doğrulanması

Dosyaları yalnız [bu deponun sürümler sayfasından](https://github.com/brkyyrr/saat-koprusu/releases) indirin. İki dosya da şu imzayı taşır:

```
SHA-256: 9b461af55d555b17f7c6b0ee33fdc2061b048803edf09266341f9bd59ad1689c
```

Bilgisayarda doğrulamak için: `apksigner verify --print-certs SaatKoprusu-1.9.apk`. Uygulama kurulduktan sonra Android, farklı imza taşıyan bir dosyayla güncellenmesine izin vermez.

## Sınırlar

- **Bildirim erişimi güçlü bir izindir.** Android bu izni "yalnız WhatsApp" olarak sınırlandırmaz. Süzme işlemini uygulama yapar; ilgili kod [`Kopru.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/Kopru.kt) ve [`KopruKurallari.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/KopruKurallari.kt) dosyalarındadır.
- **Site hatırlatmaları tarayıcının verdiği adrese dayanır.** Yalnız Chrome, Edge ve Brave bildirimleri kabul edilir ve sitenin adresi tam olarak eşleşmelidir. Saatten verilen **Bitti** ve **Ertele** yanıtları yalnız bu sitenin bildirimindeki düğmelere basar.
- **Yol tarifi açıkken Google Haritalar bildirimleri okunur.** Yalnız süren yol tarifi saate iletilir; konum paylaşımı gibi diğer Haritalar bildirimleri okunup bırakılır, iletilmez ve kaydedilmez. Gittiğiniz yer kaydedilmez. İlgili kod [`YolKurallari.kt`](app/src/main/java/nodomain/freeyourgadget/gadgetbridge/kopru/YolKurallari.kt) dosyasındadır.
- **İlaç listesi sağlık bilgisidir.** Liste ve kayıtlar yalnız uygulamanın telefondaki özel alanında, şifrelenmeden durur; diğer uygulamalar bu alana erişemez ve Android yedeğine eklenmez. Hatırlatma bildirimi, ilacın adını saatinizde gösterir.
- **Nabız yayınını siz başlatırsınız.** Bilekten müzik, saatin yaydığı nabız değerini okur. Yayın açıkken yakındaki başka cihazlar da bu değeri alabilir; kullanmadığınızda yayını kapatın.
- **Hava durumu eklentisi internete bağlanır.** Yalnız Open-Meteo'ya seçtiğiniz şehri sorar, bildirimlerinize erişemez. Her internet bağlantısında olduğu gibi IP adresiniz karşı tarafça görülür. Eklenti isteğe bağlıdır; kurulmadığında diğer bütün özellikler çalışır.
- **Uygulama ve eklenti aynı imzayı taşır.** Aralarında yalnız hava durumu bilgisi ve seçtiğiniz şehir aktarılır; bu, kaynak kodda görülebilir.
- **Saatin yazılımı Huawei'ye aittir.** Saatin içindeki işlemler denetlenemez. Bluetooth trafiğini dinleyip çözmeye yönelik ayrı bir test yapılmamıştır.
- **Kilidi açık telefonunuza erişen biri** verilerinize ulaşabilir. Uygulama içinden aldığınız yedek dosyası şifresizdir; sağlık kayıtlarınızı ve saatin eşleşme anahtarını içerir. Bu dosyayı kimseyle paylaşmayın.
- **Gadgetbridge'in tamamı satır satır incelenmemiştir.** Taramalar, bu uygulamada kullanılan bölümlere odaklanmıştır.

## Güvenlik açığı bildirimi

Güvenlik açıkları için lütfen herkese açık bir konu açmayın; [özel bildirim formunu](https://github.com/brkyyrr/saat-koprusu/security/advisories/new) kullanın. Güvenlik güncellemeleri yalnız son sürüm için yayımlanır.
