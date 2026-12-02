# Kıyametin Öncüleri – Android Başlatıcısı (resmi olmayan)

Windows'a özel MMORPG **Kıyametin Öncüleri**'ni Android tabletlerde
(hedef: Samsung Galaxy Tab S10 FE, Mali-G68) tek dokunuşla çalıştırmak için
[Winlator](https://github.com/brunodev85/winlator) tabanlı bir başlatıcı.
Oyunun geliştiricileriyle bağlantılı değildir. **APK içinde oyun dosyası yoktur**;
resmi launcher yalnızca kullanıcının onayıyla resmi siteden indirilir.

## Tablete kurulum
1. Bu depodaki **Releases → "Son sürüm"** sayfasını tabletin tarayıcısında açın.
2. `KiyametinOnculeri.apk` dosyasını indirin, açın, "bilinmeyen kaynaklardan
   yüklemeye" izin verin ve kurun.
3. Yeni sürümler aynı imzayla derlendiği için üstüne kurulabilir; oyun verileri silinmez.

## Depo yapısı
| Klasör | İçerik |
|---|---|
| `android/` | Android uygulaması (Winlator uygulamasının değiştirilmiş hâli, LGPL-2.1) |
| `upstream-src/` | APK'daki derlenmiş bileşenlerin kaynakları/yamaları: Vortek, Gladio, glibc yamaları, android_alsa |
| `.github/workflows/build-apk.yml` | Her push'ta APK'yı derleyen GitHub Actions iş akışı |

Lisanslar: `LICENSE` (LGPL-2.1) ve `THIRD_PARTY_NOTICES`. Geliştirme notları: `KIYAMET_NOTES.md`.
