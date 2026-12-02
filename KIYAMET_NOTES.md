# Kıyametin Öncüleri başlatıcısı: geliştirme notları

## Paket adı (applicationId) engeli
Winlator'ın hazır derlenmiş Linux ortamı (`app/app/src/main/assets/rootfs.tzst`)
`/data/data/com.winlator/...` yolunu 165 dosyada sabit olarak içeriyor:
ELF yorumlayıcı yolu (`ld-linux-aarch64.so.1`), `ld.so.cache`, Wine (`ntdll.so`,
`wineserver`), fontconfig, ALSA, PulseAudio. Ayrıca native kodda da geçiyor
(`cpp/*/include/*.h`, `android_alsa`, `vortek`, `gladio`).

Bu yüzden applicationId şimdilik `com.winlator` olarak kalıyor. Seçenekler:
1. `com.winlator` olarak kalmak. En güvenli yol, ama cihazdaki gerçek Winlator ile aynı anda kurulamaz.
2. Aynı uzunlukta (12 karakter) bir ad seçip derleme sırasında tüm `.tzst`
   arşivlerini ve native başlık dosyalarını bayt düzeyinde yamalamak (ör. `com.kiyametl`).
3. glibc, Wine ve Mesa'yı yeni önekle sıfırdan derlemek. Bu ortamda mümkün değil.

## Doğrulanamayanlar
- kiyametoyun.net bu geliştirme ortamından erişilebilir değil. Launcher'ın türü,
  32/64-bit oluşu, DirectX sürümü ve hile koruması henüz doğrulanmadı.
- Türkçe karakterler: oyun Türkçe ANSI kod sayfası (cp1254) bekliyorsa Wine'a
  `LC_ALL=tr_TR.UTF-8` verilmesi gerekebilir. (b) aşamasında test edilecek.
