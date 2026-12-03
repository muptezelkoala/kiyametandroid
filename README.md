# Kıyametin Öncüleri – Android (Termux) Başlatıcısı

> **Resmi değildir.** Bu proje Kıyametin Öncüleri oyun ekibiyle bağlantılı değildir.
> Depoda oyun dosyası, launcher ya da Microsoft bileşeni **yoktur**; hepsi kurulum
> sırasında kendi resmi kaynaklarından, sizin onayınızla indirilir.

Windows'a özel MMORPG **Kıyametin Öncüleri**'ni Android tabletlerde Termux üzerinden
çalıştırmak için kurulum betiği ve `kiyamet` komutu.

**Mimari:** Termux + Termux:X11 + glibc (Termux glibc-repo) + Box64 + Wine (WoW64) +
WineD3D → VirGL. Ses için PulseAudio kullanılır.

**Hedef cihaz:** Samsung Galaxy Tab S10 FE (Exynos 1380, Mali-G68, Android 14+). Diğer
arm64 cihazlarda da çalışabilir.

## Gereksinimler
- **Termux:** F-Droid ya da [GitHub](https://github.com/termux/termux-app/releases) sürümü.
  Play Store sürümü eskidir, kullanmayın.
- **Termux:X11:** [GitHub releases](https://github.com/termux/termux-x11/releases) sayfasından
  `app-arm64-v8a-debug.apk`.
- En az **6 GB** boş alan. Wine, prefix, WebView2 ve oyun bu alanı kullanır.
- İsteğe bağlı: Bluetooth klavye ve fare.

## Kurulum
Termux'u açıp şunu yazın:
```bash
curl -fsSL https://raw.githubusercontent.com/muptezelkoala/kiyametandroid/main/install.sh | bash
```
Ya da:
```bash
pkg install -y git && git clone https://github.com/muptezelkoala/kiyametandroid && cd kiyametandroid && bash install.sh
```
Kurulum sırasında depolama izni istenir. İzin verin; İndirilenler klasörüne
`~/storage/downloads` üzerinden erişilecek.

## Kullanım
| Komut | Ne yapar |
|---|---|
| `kiyamet doctor` | Kurulumu kontrol eder |
| `kiyamet test-gl` | X11 + VirGL grafik testi (`glxinfo`) |
| `kiyamet test-wine` | Wine testi (sürüm + `winecfg` penceresi) |
| `kiyamet inspect <dosya>` | Kurulum dosyasını inceler; hiçbir şeyi değiştirmez |
| `kiyamet setup [dosya]` | Resmi kurulum dosyasını onayınızla Wine'da çalıştırır; dosya verilmezse İndirilenler ve alt klasörlerinde (ör. `Kıyamet Launcher`) arar |
| `kiyamet` | Launcher'ı açar (oyna) |
| `kiyamet logs` | Logları zip'leyip `İndirilenler/KiyametLoglari` klasörüne koyar |
| `kiyamet stop` | Wine, X11, VirGL ve sesi kapatır |
| `kiyamet webview2 ...` | WebView2: `durum`, `kur <cab>`, `arguman ac/kapat`, `kayit`, `kayit-sil` |
| `kiyamet wine-surum [sürüm]` | Wine sürümünü gösterir/değiştirir (ör. `proton-11.0-3`) |

Ayarlar `~/.config/kiyamet/kiyamet.conf` dosyasında: çözünürlük, FPS limiti, grafik yolu,
Box64 ön ayarı (`guvenli` / `dengeli` / `hizli`), ses ve Türkçe yerel ayar. Bu dosyadaki
her komut kendi logunu `~/kiyamet-logs/` altına yazar.

## Wine mi, Proton mu?
Varsayılan **Wine 10.0** (WoW64). Valve'ın oyun düzeltmelerini içeren **Proton** tabanlı Wine de
kullanılabilir: `kiyamet wine-surum proton-11.0-3`. Her sürüm ayrı bir prefix kullanır; geçişten
sonra launcher'ı yeniden kurun. Her iki derleme de WoW64'tür. Böylece 32-bit kurulum ve launcher
ile 64-bit oyun istemcisi aynı Wine içinde, Box86 olmadan çalışır. Not: Proton'un DXVK avantajı,
Mali'nin Vulkan sürücüsüne glibc ortamından erişilemediği sürece kullanılamaz.

## Dokunmatik, klavye ve fare
Termux:X11'in kendi girdi iletimi kullanılır. `kiyamet` bu ayarları `termux-x11-preference` ile
otomatik yapar (ekran çözünürlüğü `RESOLUTION` ile aynı olur, Wine masaüstü ekranı doldurur).
Elle yapmak isterseniz Termux:X11 → **Preferences** bölümünde:
- **Touchscreen input mode:** *Direct touch*. Dokunmak sol tık, uzun basmak sağ tıktır.
- **Capture external pointer devices when possible:** açık (Bluetooth fare için).
- **Prefer scancodes when possible:** açık (Bluetooth klavyede harf sorunları için).
- **Show additional keyboard:** açık. Ekranda Esc, Tab ve F tuşları satırı görünür.

## Bilinen sorunlar
- **WebView2 (durduruldu, 2026-12-03):** Launcher (Tauri) arayüzünü tamamen WebView2 ile çiziyor.
  Tablette (Exynos 1580 / Xclipse 540, 7,6 GB RAM) Box64 + Proton 11 altında WebView2 başlıyor ama
  sayfayı hiç göstermiyor; launcher penceresi açılmıyor. Denenenler: Fixed Version 158 ve 135
  (x64), kayıt defteri (3c), WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS ve ilke kaydı (launcher kendi
  bayraklarını verdiği için yok sayılıyor), bayrak ekleyen aracı program (`tools/wv2wrap`:
  `--no-sandbox`, tek süreç, JIT'siz, IPC zaman aşımı 600 sn, RendererCodeIntegrity kapalı,
  yazılımsal GL kapalı). Bellek ve çökme sorunları çözüldü; sayfa çizimi çözülemedi.
- **FPS limiti:** WineD3D/VirGL yolunda henüz uygulanmıyor, yalnızca DXVK'da çalışıyor.
- **Mali için Vulkan/DXVK:** Mali'nin Vulkan sürücüsüne glibc ortamından erişim henüz yok.
  Bu yüzden varsayılan yol VirGL.
- **Koruma yazılımları:** Oyunun hile koruması, imza ya da sunucu doğrulaması Wine altında
  çalışmazsa bunlar **atlatılmaz**; sorun raporlanır.

## Lisans
Betikler MIT lisanslıdır (`LICENSE`). İndirilen bileşenler kendi lisanslarına tabidir
(`THIRD_PARTY_NOTICES`). Önceki Winlator tabanlı deneme `winlator-arsiv` dalında duruyor.
