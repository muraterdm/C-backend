# Nöbet Takvimi – Android uygulaması

Nöbet Takvimi web uygulamasını (https://muraterdm.github.io/C-backend/) telefonda açan küçük bir Android
uygulaması. Web sürümünden farkı: **Takvime ekle → Telefon takvimine ekle** ile ayın bütün nöbetlerini tek
dokunuşla telefonun takvimine (Samsung Takvim, Google Takvim…) doğrudan yazar.

- Takvim seçilebilir (Google hesabı ya da telefondaki takvim).
- Aynı nöbet iki kez eklenmez; liste değişip tekrar eklenince o kişinin eski etkinlikleri güncellenir.
  Sadece bu uygulamanın eklediği etkinliklere dokunulur.
- Fotoğraf okuma, isimler, ayarlar web sürümüyle aynıdır (uygulama web sayfasını yükler, güncellemeler kendiliğinden gelir).

## İndirme

https://github.com/muraterdm/C-backend/releases/download/nobet-takvimi-apk/nobet-takvimi.apk

Telefonda bağlantıyı aç → dosyaya dokun → **Yükle** (ilk seferde "bilinmeyen kaynaklardan yüklemeye izin ver" ister).

## Derleme

`nobet-android/` değişince GitHub Actions (`.github/workflows/nobet-takvimi-android.yml`) APK'yı derleyip
yukarıdaki bağlantıya koyar. Yerelde: Android SDK kuruluyken `cd nobet-android && gradle assembleRelease`.

`nobet-takvimi.keystore` güncellemelerin eski kurulumun üstüne yüklenebilmesi için sabit imza anahtarıdır
(şifresi `app/build.gradle` içinde). Depo herkese açık olduğundan bu anahtar gizli değildir; uygulama mağazada
yayınlanacaksa yeni, gizli bir anahtarla değiştirilmeli.
