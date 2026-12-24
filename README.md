<p align="center"><img src="onizleme/kapak.png" alt="Saat Köprüsü uygulamasının üç ekranı: kadranlar, bugünün özeti ve kadran ayrıntısı"></p>

<p align="center">
<a href="https://github.com/brkyyrr/saat-koprusu/releases/latest"><b>⬇ Uygulamayı indir</b></a> ·
<a href="#kurulum"><b>Kurulum</b></a> ·
<a href="GUVENLIK.md"><b>Güvenli mi?</b></a> ·
<a href="#sık-sorulanlar"><b>Sık sorulanlar</b></a> ·
<a href="https://github.com/brkyyrr/watch-gt5-kadranlari"><b>12 ücretsiz kadran</b></a> ·
<a href="README.en.md"><b>English</b></a>
</p>

Saat Köprüsü, Huawei Watch GT 5'i Huawei Health olmadan kullanmanı sağlayan bir Android uygulaması. WhatsApp mesajların, SMS'lerin ve aramaların saate gelir; kadranlarını, hava durumunu ve alarmlarını telefondan yönetirsin. **Uygulamanın internet izni yoktur**, verilerin telefonunda kalır. Telefonunun diline göre Türkçe ya da İngilizce açılır.

![Uygulamanın beş ekranı](onizleme/ekranlar.png)

<sub>Ekranlardaki adım, nabız ve uyku değerleri örnektir.</sub>

## Neler yapar

- **Bildirimler:** WhatsApp, SMS ve aramalar saate gider. Diğer uygulamaların bildirimleri okunmadan atlanır.
- **Hazır cevaplar:** Mesaja saatten "Yoldayım" gibi kendi yazdığın cevaplarla karşılık verirsin.
- **Doğrulama kodları gizli:** Banka ya da şifre kodu içeren SMS'in geldiğini görürsün, içeriği saatte görünmez.
- **Kadranlar:** Saatindeki kadranları resimleriyle görür, birini seçer, siler ya da yenisini yüklersin.
- **Hava durumu:** Seçtiğin şehrin havası saatinde ve uygulamada görünür. Konumuna bakılmaz.
- **Sabah özeti:** Her sabah ne kadar uyuduğunu, havayı ve saatin pilini tek bildirimde söyler.
- **Sağlık:** Adım, nabız ve uyku kayıtlarını saatten alır, grafik olarak gösterir.
- **Diğerleri:** Saati çaldırma, saat alarmları, saatten aranacak kişiler, müzik kumandası, pil uyarısı.

## Kurmadan önce

| | Ne lazım | Bilmen gereken |
|:---:|---|---|
| ⌚ | **Huawei Watch GT 5** | 46 mm modelde, HarmonyOS 6.0 ile denendi. Başka saatler desteklenmez |
| 📱 | **Android 12 ya da üstü** | iPhone'da çalışmaz |
| 🔗 | **Tek bağlantı** | Saat aynı anda tek uygulamaya bağlanır. Bunu kullanırken Huawei Health saatle çalışmaz |

## Kurulum

1. **İndir.** [Son sürüm](https://github.com/brkyyrr/saat-koprusu/releases/latest) sayfasından `SaatKoprusu` ile başlayan dosyayı telefonuna indir. Saatinde hava durumu da istiyorsan `SaatKoprusuHava` dosyasını da al.
2. **Kur.** Dosyaya dokun. Telefon "bilinmeyen kaynak" izni isterse ver, kurulumdan sonra kapatabilirsin.
3. **Adımları tamamla.** Uygulamadaki **Kurulumu tamamla** bölümü gereken izinleri sırayla açar ve her birinin nedenini yazar.
4. **Saati ekle.** Saatin daha önce Huawei Health'e bağlandıysa iki yolun var:
   - **Sıfırlamadan:** Huawei hesabının 17 haneli numarasını eşleşme anahtarı ("Auth key") olarak girersin. Nasıl bulunacağı [Gadgetbridge'in Huawei sayfasında](https://gadgetbridge.org/basics/pairing/huawei-honor-pairing/) anlatılır. Bu numarayı kimseyle paylaşma.
   - **Sıfırlayarak:** Saati fabrika ayarlarına döndürüp yeni saat gibi eklersin. Saatteki veriler silinir.
5. **Şehrini seç.** Hava eklentisini kurduysan **Bugün** sekmesindeki **Şehir seç**'e dokun.

## Güvenli mi?

<a href="https://github.com/brkyyrr/saat-koprusu/actions/workflows/guvenlik.yml"><img src="https://github.com/brkyyrr/saat-koprusu/actions/workflows/guvenlik.yml/badge.svg" alt="Otomatik güvenlik denetiminin durumu"></a>

Uygulama internete çıkamaz, yani bildirimlerini hiçbir yere gönderemez. Telefonda ona dışarıdan saldırmayı denedim, kodu ve kütüphaneleri taradım, bulduklarımı düzelttim ve garanti edemediklerimi de yazdım: **[güvenlik raporu](GUVENLIK.md)**. Denetim her değişiklikte yeniden çalışır.

## Hangi izni neden istiyor

| İzin | Neden |
|---|---|
| Yakındaki cihazlar | Saatle Bluetooth üzerinden konuşmak için |
| Bildirim erişimi | WhatsApp, SMS ve aramaları saate iletmek için. İstemediğini uygulamada kapatırsın |
| Arka planda çalışma | Telefon uykudayken de mesaj gelsin diye |

İnternet, konum, rehber, SMS okuma ve arama kaydı izni **istemez**. Hava durumu ayrı bir eklentidir: internete yalnız o çıkar, [Open-Meteo](https://open-meteo.com)'ya yalnız seçtiğin şehri sorar ve bildirimlerini göremez.

## Sık sorulanlar

**Bazı kadranların resmi neden yok?** Saat telefona kadranın yalnız adını gönderir. Benim [on iki kadranımın](https://github.com/brkyyrr/watch-gt5-kadranlari) resmi uygulamanın içindedir, bu uygulamadan yüklediklerinin resmi kendiliğinden eklenir. Kalanlara dokunup **Resim seç** ile kendi resmini koyabilirsin.

**Mesajlar bir süre sonra gelmiyor.** Telefon uygulamayı uyutuyor olabilir. **Kurulumu tamamla** bölümünde **Arka planda çalışma** ve **Otomatik başlatma** adımları kaldıysa tamamla. Xiaomi telefonlar güncellemeden sonra bu izni kapatabilir.

**Bildirim erişimi düğmesi gri, basılmıyor.** Uygulama bilgisi ekranını aç, sağ üstte ⋮ simgesine dokun ve **Kısıtlanmış ayarlara izin ver**'i seç.

**Play Protect kurdurmuyor.** Bildirim okuyan ve mağaza dışından gelen uygulamalarda olur. Play Protect'i kapatmanı önermem; kodu inceleyip uygulamayı kendin de derleyebilirsin.

**Saatimin yazılımını güncelleyeyim mi?** Yalnız 6.0 denendi. 6.1 ve sonrasında saat, mağaza dışından kadranları reddedebilir.

## Geliştirici için

Kaynak, Gadgetbridge deposunun [`0a56a2c2`](https://codeberg.org/Freeyourgadget/Gadgetbridge/commit/0a56a2c2a2e9c1ceb0b80703bd35b5cb28e5647f) sürümüdür. İlk commit onun değiştirilmemiş halidir, sonrakiler benim değişikliklerimdir. Uygulama `kopru` adlı ayrı bir ürün sürümüdür (`app/src/kopru`, `.../gadgetbridge/kopru`), hava eklentisi `hava` modülündedir. Android SDK gerekir; JDK 21 ile derlendi.

```sh
./gradlew :app:assembleKopruDebug                       # uygulama
./gradlew :hava:assembleRelease                         # hava eklentisi
./gradlew -PkopruTest :app:testKopruDebugUnitTest --tests "*kopru*"
python -X utf8 araclar/denetle.py uygulama.apk          # izin ve dışa açık parça denetimi (Windows)
```

Uygulama ile eklenti aynı anahtarla imzalanmalıdır, yoksa hava durumu gelmez.

## Lisans ve teşekkür

[AGPL-3.0](LICENSE). Saatle konuşan bölüm [Gadgetbridge](https://gadgetbridge.org) gönüllülerinin emeğidir; özgün tanıtımı [burada](README.gadgetbridge.md). Değişiklikler Aralık 2026'da yapıldı. Hava verisi: [Open-Meteo](https://open-meteo.com) (CC BY 4.0). Yazı tipi: Roboto Flex (SIL OFL).

Bu proje Huawei'nin ya da Gadgetbridge'in resmî ürünü değildir; sorunları lütfen onlara değil, [buraya](https://github.com/brkyyrr/saat-koprusu/issues) yaz.
