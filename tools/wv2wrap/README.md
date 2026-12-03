# wv2wrap

WebView2 tarayıcı sürecine (`msedgewebview2.exe`) komut satırı bayrağı ekleyen küçük aracı.
`kiyamet webview2 arguman ac` tarafından runtime klasörüne kurulur, `arguman kapat` ile kaldırılır.

**Neden gerekli:** Kıyamet launcher'ı (Tauri) WebView2'ye kendi bayraklarını veriyor. WebView2 bu durumda
`WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS` değişkenini ve ilke kaydını yok sayıyor. Oysa Wine,
Chromium'un sandbox'ını desteklemediği için sayfa çizici süreç ancak `--no-sandbox` ile açılabiliyor.

**Nasıl çalışır:** Gerçek `msedgewebview2.exe`, `msedgewebview2_real.exe` adını alır. Aracı,
`kiyamet-wv2-args.txt` dosyasındaki bayrakları program adının hemen arkasına ekleyip gerçek programı
başlatır, bitmesini bekler ve onun çıkış kodunu döndürür. Runtime dosyalarının içeriği değişmez.

Derleme (depodaki `msedgewebview2.exe` bununla üretildi):

    x86_64-w64-mingw32-gcc -municode -mwindows -O2 -s -Wall -o msedgewebview2.exe wv2wrap.c

Lisans: MIT (depo kökündeki LICENSE).
