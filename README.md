# B618s-22d Modem Asistanı (Android APK Projesi)

Bu proje, **Huawei B618s-22d** (4.5G Cat 11 / Superbox) modemine yerel ağdan (`192.168.8.1`) bağlanıp:

- **RSRP, RSRQ, SINR, RSSI, Cell ID, aktif bant** değerlerini okur,
- **0–100 arası Sinyal Skoru** hesaplar,
- **"Sorun ne? Ne yapmalıyım?"** başlığı altında canlı Türkçe teşhis verir,
- **Tek tıkla LTE bant kilitleme** (`AUTO`, `B1`, `B3`, `B7`, `B20`, `B1+B3`, `B3+B7`, `B1+B3+B7`) yapar,
- **Modemi evde nereye koymalıyım?** aracıyla oda/pencere ölçümlerini kıyaslayıp en iyi noktayı seçer,
- Modeme bağlı değilken bile denenebilmesi için **Demo Modu** içerir.

## GitHub'dan APK Nasıl Oluşturulur?

1. Bu ZIP dosyasını bilgisayarına/telefonuna indir ve **klasöre çıkar**.
2. GitHub'da yeni bir **Repository** oluştur (ör. `b618-modem-asistani`).
3. Klasörün **içindeki** tüm dosyaları (`.github` gizli klasörü dahil!) repo ana dizinine yükle (`git push` veya GitHub web üzerinden yükleme).
   - **Önemli:** `.github/workflows/build-apk.yml` dosyasının mutlaka repo içinde olduğundan emin ol.
4. GitHub'da **Actions** sekmesine gir.
5. **Build Android APK** iş akışı otomatik başlar (başlamazsa sol menüden seçip **Run workflow** tuşuna bas).
6. Yaklaşık 2–3 dakika içinde yeşil tik (`✓`) çıkınca çalışmanın içine gir.
7. En alttaki **Artifacts** bölümünden **`B618ModemAsistani-debug-apk`** dosyasını indir.
8. İnen ZIP'in içindeki **`app-debug.apk`** dosyasını Android telefonuna yükle ve kur!

## Kullanım İpuçları

- Telefonun modemin Wi-Fi ağına bağlı olduğundan emin ol.
- Varsayılan IP: `192.168.8.1`, Kullanıcı adı: `admin`, Şifre: modeminin arayüz şifresi.
- Güvenlik için şifre kod içine gömülü değildir; uygulama içinde kendin girersin.
