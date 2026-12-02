# Kıyametin Öncüleri başlatıcısı: geliştirme notları

## Paket adı: `com.kiyamet`
Winlator'ın hazır derlenmiş Linux ortamı `/data/data/com.winlator/...` yolunu
458 yerde sabit olarak içeriyordu. Bunlar 8 `.tzst` arşivinde (rootfs içinde
165 dosya) ve native kaynak kodda bulunuyordu. ELF yorumlayıcı yolu,
`ld.so.cache`, Wine, fontconfig, ALSA, PulseAudio ve Vortek ICD bu yolu kullanıyor.

`tools/repackage_path.py` bu yolları **aynı uzunlukta** kalacak şekilde
`/data/data//com.kiyamet` olarak değiştirir. Linux'ta `//` ile `/` aynı yeri
gösterir. Uzunluğun korunması şart: glibc'nin yükleyicisi (`ld.so`) varsayılan
kütüphane klasörlerinin uzunluğunu derleme anında sabit olarak saklıyor.
İlk denemede yol kısaltılıp NUL ile doldurulmuştu; bu, kütüphane aramasını
bozdu ve Wine açılır açılmaz kapandı.

Upstream Winlator'dan yeni varlık alınırsa betik **orijinal** arşivler üzerinde yeniden çalıştırılmalı ve
`GameSetup.ASSETS_REVISION` artırılmalı (cihazdaki eski kurulum otomatik silinip yeniden kurulur):
`python3 tools/repackage_path.py com.winlator com.kiyamet android/app/src/main/assets`

Java paket adı (`namespace com.winlator`) bilerek değiştirilmedi, çünkü JNI
fonksiyon adları bu ada bağlı. Yalnızca `applicationId` değişti.

## Doğrulanamayanlar
- kiyametoyun.net bu geliştirme ortamından erişilebilir değil. Launcher'ın türü,
  32/64-bit oluşu, DirectX sürümü ve hile koruması henüz doğrulanmadı.
- Türkçe karakterler: oyun Türkçe ANSI kod sayfası (cp1254) bekliyorsa Wine'a
  `LC_ALL=tr_TR.UTF-8` verilmesi gerekebilir. (b) aşamasında test edilecek.
