#!/data/data/com.termux/files/usr/bin/bash
# Kıyametin Öncüleri – Termux kurulum betiği
# Kullanım:
#   curl -fsSL https://raw.githubusercontent.com/muptezelkoala/kiyametandroid/main/install.sh | bash
# ya da:
#   git clone https://github.com/muptezelkoala/kiyametandroid && cd kiyametandroid && bash install.sh
#
# Resmi oyun ekibiyle bağlantılı değildir. Bu betik oyun dosyası indirmez.

set -euo pipefail

REPO_URL="https://github.com/muptezelkoala/kiyametandroid"
WINETRICKS_VERSION="20260125"

# --- curl | bash ile çalıştırıldıysa: depoyu indirip oradan devam et ----------
SELF="${BASH_SOURCE[0]:-}"
if [ -z "$SELF" ] || [ ! -f "$(dirname "$SELF")/lib/common.sh" ]; then
    SRC="$HOME/.kiyamet/src"
    command -v git >/dev/null 2>&1 || pkg install -y git
    if [ -d "$SRC/.git" ]; then git -C "$SRC" pull --ff-only; else git clone --depth 1 "$REPO_URL" "$SRC"; fi
    exec bash "$SRC/install.sh" "$@"
fi
KIYAMET_SRC="$(cd "$(dirname "$SELF")" && pwd)"
# shellcheck source=lib/common.sh
. "$KIYAMET_SRC/lib/common.sh"

require_termux
mkdir -p "$KIYAMET_HOME/bin" "$KIYAMET_HOME/wine" "$(dirname "$KIYAMET_CONF")"
[ -f "$KIYAMET_CONF" ] || cp "$KIYAMET_SRC/config/kiyamet.conf" "$KIYAMET_CONF"
load_config
start_log install

# --- 1. Termux paketleri ------------------------------------------------------
msg "1/6 Termux paketleri güncelleniyor…"
pkg update -y
apt-get -y -o Dpkg::Options::=--force-confnew full-upgrade
pkg install -y x11-repo glibc-repo
pkg update -y
pkg install -y termux-x11-nightly pulseaudio virglrenderer-android \
               git gh wget curl tar xz-utils zip unzip cabextract p7zip python

# --- 2. glibc ortamı + Box64 + Mesa -------------------------------------------
msg "2/6 glibc ortamı, Box64 ve Mesa kuruluyor…"
pkg install -y glibc-runner box64-glibc mesa-glibc libx11-glibc
OPTIONAL_GLIBC="mesa-demos-glibc freetype-glibc fontconfig-glibc libpulse-glibc alsa-lib-glibc libgnutls-glibc
 libxext-glibc libxrender-glibc libxrandr-glibc libxi-glibc libxcursor-glibc libxinerama-glibc libxcomposite-glibc
 libxfixes-glibc libxxf86vm-glibc libxkbcommon-glibc vulkan-icd-loader-glibc"
# Tanı araçları (bionic): X eklenti listesi ve Termux'un kendi Mesa'sı ile glxinfo
OPTIONAL_GLIBC="$OPTIONAL_GLIBC xorg-xdpyinfo mesa-demos"
for p in $OPTIONAL_GLIBC; do
    if pkg install -y "$p" >/dev/null 2>&1; then echo "  [tamam] $p"; else warn "  $p kurulamadı (isteğe bağlı)"; fi
done

# Termux glibc deposu tutarsızlığı: mesa-glibc 24.2.6 (libLLVM) "libxml2.so.2" istiyor ama
# libxml2-glibc 2.15 yalnızca "libxml2.so.16" sağlıyor. Bu yüzden Mesa'nın GLX kütüphanesi
# yüklenemiyor ve her OpenGL programı "couldn't find RGB GLX visual" veriyor.
# libxml2'yi yalnızca LLVM kullanıyor (Mesa çizim yolu kullanmıyor); uyumluluk bağlantısı yeterli.
pkg install -y libxml2-glibc >/dev/null 2>&1 || true
if [ ! -e "$GLIBC_PREFIX/lib/libxml2.so.2" ] && [ -e "$GLIBC_PREFIX/lib/libxml2.so.16" ]; then
    ln -s libxml2.so.16 "$GLIBC_PREFIX/lib/libxml2.so.2"
    msg "  libxml2.so.2 -> libxml2.so.16 uyumluluk bağlantısı eklendi (Mesa GLX için)."
fi

# --- 3. Wine (WoW64) ------------------------------------------------------------
msg "3/6 Wine $WINE_VERSION (amd64-wow64) indiriliyor…"
if [ ! -x "$WINE_DIR/bin/wine" ]; then
    archive="$KIYAMET_HOME/wine/wine-$WINE_VERSION-amd64-wow64.tar.xz"
    wget -q --show-progress -O "$archive" "$WINE_BUILDS_URL/$WINE_VERSION/wine-$WINE_VERSION-amd64-wow64.tar.xz" \
        || die "Wine indirilemedi. WINE_VERSION ayarını kontrol edin ($KIYAMET_CONF)."
    tar -xf "$archive" -C "$KIYAMET_HOME/wine"
    rm -f "$archive"
    [ -x "$WINE_DIR/bin/wine" ] || die "Wine arşivi beklenen klasöre açılmadı: $WINE_DIR"
else
    msg "  Wine zaten kurulu: $WINE_DIR"
fi

# Android'de /tmp yok: Wine'ın sunucu klasörünü prefix içine taşı (aynı uzunlukta yol yaması).
python3 "$KIYAMET_SRC/lib/patch_wine.py" "$WINE_DIR" || die "Wine yamalanamadı (log: $LOG_FILE)."

# Wine sarmalayıcıları (winetricks ve diğer araçlar "wine" komutunu bunlardan çağırır)
for w in wine wine64 wineserver; do
    target="wine"; [ "$w" = "wineserver" ] && target="wineserver"
    cat > "$KIYAMET_HOME/bin/$w" <<EOF
#!/data/data/com.termux/files/usr/bin/bash
. "$KIYAMET_SRC/lib/common.sh"
load_config
setup_wine_env
exec env LANG="\$WINE_LOCALE" LC_ALL="\$WINE_LOCALE" "\$BOX64" "\$WINE_DIR/bin/$target" "\$@"
EOF
    chmod +x "$KIYAMET_HOME/bin/$w"
done

# --- 4. winetricks --------------------------------------------------------------
msg "4/6 winetricks ($WINETRICKS_VERSION) indiriliyor…"
if wget -q -O "$KIYAMET_HOME/bin/winetricks" \
    "https://raw.githubusercontent.com/Winetricks/winetricks/$WINETRICKS_VERSION/src/winetricks"; then
    chmod +x "$KIYAMET_HOME/bin/winetricks"
else
    warn "winetricks indirilemedi; fontlar atlanacak."
fi

# --- 5. kiyamet komutu ----------------------------------------------------------
msg "5/6 'kiyamet' komutu kuruluyor…"
chmod +x "$KIYAMET_SRC/bin/kiyamet"
ln -sf "$KIYAMET_SRC/bin/kiyamet" "$PREFIX/bin/kiyamet"

# --- 6. Depolama izni ------------------------------------------------------------
if [ ! -d "$HOME/storage/downloads" ]; then
    msg "6/6 İndirilenler klasörüne erişim için depolama izni isteniyor (açılan pencerede İzin Ver)…"
    termux-setup-storage || true
else
    msg "6/6 Depolama izni zaten var."
fi

echo
msg "Kurulum tamamlandı. Log: $LOG_FILE"
cat <<'EOF'

Sıradaki adımlar:
  1) Termux:X11 uygulaması kurulu değilse GitHub'dan kurun:
     https://github.com/termux/termux-x11/releases  (app-arm64-v8a-debug.apk)
  2) Tüm testler tek komutta (sonunda gönderilecek zip'i üretir):
       kiyamet test-hepsi
  Sorun olursa:  kiyamet logs   (İndirilenler/KiyametLoglari'na zip bırakır)
EOF
