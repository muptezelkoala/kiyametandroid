# shellcheck shell=bash
# Kıyametin Öncüleri – ortak fonksiyonlar (install.sh ve kiyamet tarafından kullanılır)

KIYAMET_HOME="${KIYAMET_HOME:-$HOME/.kiyamet}"
KIYAMET_CONF="${KIYAMET_CONF:-$HOME/.config/kiyamet/kiyamet.conf}"
GLIBC_PREFIX="$PREFIX/glibc"
BOX64="$GLIBC_PREFIX/bin/box64"
WINE_BUILDS_URL="https://github.com/Kron4ek/Wine-Builds/releases/download"

msg()  { printf '\033[1;36m[kiyamet]\033[0m %s\n' "$*"; }
warn() { printf '\033[1;33m[uyarı]\033[0m %s\n' "$*" >&2; }
die()  { printf '\033[1;31m[hata]\033[0m %s\n' "$*" >&2; exit 1; }

require_termux() {
    [ -n "$PREFIX" ] && [ -d "$PREFIX" ] && [[ "$PREFIX" == *com.termux* ]] \
        || die "Bu betik yalnızca Termux içinde çalışır (F-Droid veya GitHub sürümü)."
    [ "$(uname -m)" = "aarch64" ] || die "Yalnızca arm64 (aarch64) cihazlar desteklenir. Bu cihaz: $(uname -m)"
}

load_config() {
    # Varsayılanlar (config dosyası yoksa ya da eksikse)
    WINE_VERSION="10.0"; WINEPREFIX_DIR="$KIYAMET_HOME/prefix"; WINE_LOG_LEVEL="err"
    LAUNCHER_EXE=""; RESOLUTION="1280x720"; FPS_LIMIT="60"; GRAPHICS="virgl"
    VIRGL_GL_VERSION="4.0"; VIRGL_GLSL_VERSION="400"; BOX64_PRESET="dengeli"; BOX64_LOG_LEVEL="1"
    AUDIO="1"; WINE_LOCALE="tr_TR.UTF-8"; LOG_DIR="$HOME/kiyamet-logs"; LOG_KEEP="30"; EXTRA_ENV=""
    WEBVIEW2_DIR=""; WEBVIEW2_ARGS=""
    LOG_REPO=""; LOG_BRANCH="loglar"
    # shellcheck source=/dev/null
    [ -f "$KIYAMET_CONF" ] && . "$KIYAMET_CONF"
    WINE_DIR="$KIYAMET_HOME/wine/wine-$WINE_VERSION-amd64-wow64"
}

# --- Loglama --------------------------------------------------------------
# start_log <ad> : bu komutun tüm çıktısını hem ekrana hem log dosyasına yazar.
start_log() {
    mkdir -p "$LOG_DIR"
    LOG_FILE="$LOG_DIR/$(date +%Y%m%d-%H%M%S)-$1.log"
    # Eski logları temizle
    # Eski logları temizle (klasör boşken hata vermemeli: set -e + pipefail altında da çalışır)
    local old_logs
    old_logs="$(find "$LOG_DIR" -maxdepth 1 -name '*.log' -printf '%T@ %p\n' 2>/dev/null | sort -rn | tail -n +"$((LOG_KEEP + 1))" | cut -d' ' -f2-)" || true
    if [ -n "$old_logs" ]; then printf '%s\n' "$old_logs" | xargs -r -d '\n' rm -f; fi
    exec > >(tee -a "$LOG_FILE") 2>&1
    echo "=== kiyamet $1 – $(date '+%Y-%m-%d %H:%M:%S') ==="
    echo "Cihaz: $(getprop ro.product.manufacturer 2>/dev/null) $(getprop ro.product.model 2>/dev/null)," \
         "Android $(getprop ro.build.version.release 2>/dev/null), SoC: $(getprop ro.soc.model 2>/dev/null)," \
         "GPU: $(getprop ro.hardware.egl 2>/dev/null)"
    echo "Termux: ${TERMUX_VERSION:-?}  Çekirdek: $(uname -r)"
    echo "Ayarlar: WINE=$WINE_VERSION GRAPHICS=$GRAPHICS BOX64_PRESET=$BOX64_PRESET RES=$RESOLUTION AUDIO=$AUDIO"
}

# --- Box64 ayar dosyası ----------------------------------------------------
# Paketin box64rc'si + bizim program bölümlerimiz. Box64, Wine altında çalışan programın exe adıyla
# ("msedgewebview2.exe") eşleşen bölümü uygular (core.c: ApplyEnvFileEntry(box64_wine_guest_name)).
# BOX64_INSERT_ARGS bayrakları o programın komut satırına ekler. Tablette WebView2 ne
# WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS'ı ne de ilke kaydını uyguladı; bu yol WebView2'den bağımsız.
write_box64rc() {
    local out="$KIYAMET_HOME/box64.box64rc" base="$GLIBC_PREFIX/etc/box64.box64rc"
    mkdir -p "$KIYAMET_HOME" || return 1
    {
        [ -f "$base" ] && cat "$base"
        echo
        echo "# --- kiyamet (otomatik üretildi; elle değiştirmeyin) ---"
        if [ -n "$WEBVIEW2_ARGS" ]; then
            echo "[msedgewebview2.exe]"
            echo "BOX64_INSERT_ARGS=$WEBVIEW2_ARGS"
        fi
    } > "$out.tmp" && mv -f "$out.tmp" "$out"
}

# --- Box64 ön ayarları ------------------------------------------------------
box64_preset_env() {
    case "$BOX64_PRESET" in
        guvenli)
            export BOX64_DYNAREC_SAFEFLAGS=2 BOX64_DYNAREC_FASTNAN=0 BOX64_DYNAREC_FASTROUND=0 \
                   BOX64_DYNAREC_X87DOUBLE=1 BOX64_DYNAREC_BIGBLOCK=0 BOX64_DYNAREC_STRONGMEM=2 \
                   BOX64_DYNAREC_CALLRET=0 BOX64_DYNAREC_WAIT=1 ;;
        hizli)
            export BOX64_DYNAREC_SAFEFLAGS=1 BOX64_DYNAREC_FASTNAN=1 BOX64_DYNAREC_FASTROUND=1 \
                   BOX64_DYNAREC_X87DOUBLE=0 BOX64_DYNAREC_BIGBLOCK=3 BOX64_DYNAREC_STRONGMEM=0 \
                   BOX64_DYNAREC_FORWARD=512 BOX64_DYNAREC_CALLRET=1 BOX64_DYNAREC_WAIT=0 ;;
        *)  # dengeli
            export BOX64_DYNAREC_SAFEFLAGS=1 BOX64_DYNAREC_FASTNAN=1 BOX64_DYNAREC_FASTROUND=0 \
                   BOX64_DYNAREC_X87DOUBLE=1 BOX64_DYNAREC_BIGBLOCK=1 BOX64_DYNAREC_STRONGMEM=1 \
                   BOX64_DYNAREC_CALLRET=0 BOX64_DYNAREC_WAIT=1 ;;
    esac
    export BOX64_DYNAREC=1 BOX64_MMAP32=1 BOX64_LOG="$BOX64_LOG_LEVEL" BOX64_SHOWSEGV=1
    write_box64rc && export BOX64_RCFILE="$KIYAMET_HOME/box64.box64rc"
    [ "$BOX64_LOG_LEVEL" = "0" ] && export BOX64_NOBANNER=1
}

# glibc programını (box64, glxinfo…) Wine yerel ayarıyla çalıştırır.
glibc_run() { env LOCPATH="$GLIBC_PREFIX/lib/locale" LANG="$WINE_LOCALE" LC_ALL="$WINE_LOCALE" "$@"; }

# --- Wine'ı çalıştırmak için ortam ------------------------------------------
# ÖNEMLİ: Bu fonksiyonu yalnızca bir alt kabukta "( setup_wine_env; ... )" çağırın.
# Termux'un kendi (bionic) araçları ile glibc programları aynı ortamı paylaşamaz:
# LD_LIBRARY_PATH glibc'yi gösterirse pgrep, termux-x11 vb. "bad ELF magic" ile çöker.
# glibc programları kütüphanelerini kendi yorumlayıcılarıyla bulduğu için
# LD_LIBRARY_PATH hiç ayarlanmaz; glibc bin klasörü de PATH'in SONUNA eklenir.
setup_wine_env() {
    # termux-exec (bionic) glibc programlarını bozar
    unset LD_PRELOAD LD_LIBRARY_PATH BOX64_BASH
    # glibc "bin" klasörü PATH'e EKLENMEZ (ve varsa çıkarılır): Termux'un box64-glibc 0.4.4
    # paketi orada "box64-bash" bulunca FileIsShell() içinde 20 baytlık arabelleğe uzun bir
    # imza okuyup "buffer overflow detected" ile çöküyor (Wine her program başlattığında).
    # box64 ve glxinfo zaten tam yoluyla çağrılıyor.
    local p newpath="" _parts
    IFS=: read -r -a _parts <<<"$PATH"
    for p in "${_parts[@]}"; do
        [ "$p" = "$GLIBC_PREFIX/bin" ] && continue
        newpath="${newpath:+$newpath:}$p"
    done
    export PATH="$KIYAMET_HOME/bin:$newpath"
    export WINEPREFIX="$WINEPREFIX_DIR"
    export WINE="$KIYAMET_HOME/bin/wine" WINESERVER="$KIYAMET_HOME/bin/wineserver"
    export WINE_CA_CERT_PATH="$GLIBC_PREFIX/etc/ssl/certs"
    export DISPLAY="${DISPLAY:-:0}"
    # LANG/LC_ALL burada export EDİLMEZ: Termux'un (bionic) bash'i tr_TR'yi tanımadığı için
    # uyarı basar. Yerel ayar yalnızca glibc programlarına glibc_run ile verilir.
    export WINEESYNC=0 WINEFSYNC=0
    # WINELOADERNOEXEC KULLANILMAZ: Wine 11/Proton onunla "failed to map the shared user data:
    # c0000018" veriyor (0x7ffe0000 erken ayrılmıyor). Box64 preloader'ı kendisi yüklüyor
    # ("Wine preloader detected, loading ... directly"). Eski execv çökmesinin asıl nedeni
    # box64-bash'ti ve PATH düzeltmesiyle giderildi. Tabletteki box64 0.4.4 ile QEMU altında
    # Wine 10.0 ve Proton 11.0-3 için doğrulandı.
    unset WINELOADERNOEXEC
    case "$WINE_LOG_LEVEL" in
        off)  export WINEDEBUG=-all ;;
        warn) export WINEDEBUG=fixme-all,warn+all ;;
        *)    export WINEDEBUG=fixme-all ;;
    esac
    export BOX64_LD_LIBRARY_PATH="$WINE_DIR/lib/wine/x86_64-unix:$GLIBC_PREFIX/lib/box64-x86_64-linux-gnu"
    export BOX64_PATH="$WINE_DIR/bin"
    box64_preset_env

    case "$GRAPHICS" in
        virgl)
            export GALLIUM_DRIVER=virpipe __GLX_VENDOR_LIBRARY_NAME=mesa \
                   MESA_GL_VERSION_OVERRIDE="$VIRGL_GL_VERSION" \
                   MESA_GLSL_VERSION_OVERRIDE="$VIRGL_GLSL_VERSION" MESA_NO_ERROR=1 ;;
        llvmpipe)
            export GALLIUM_DRIVER=llvmpipe __GLX_VENDOR_LIBRARY_NAME=mesa ;;
        zink)
            export GALLIUM_DRIVER=zink MESA_LOADER_DRIVER_OVERRIDE=zink ;;
    esac
    if [ "${FPS_LIMIT:-0}" != "0" ]; then export DXVK_FRAME_RATE="$FPS_LIMIT"; fi
    if [ "$AUDIO" = "1" ]; then export PULSE_SERVER=tcp:127.0.0.1:4713; fi
    # WebView2 (bkz. "kiyamet webview2"): Fixed Version runtime klasörü ve Chromium bayrakları
    [ -n "$WEBVIEW2_DIR" ] && export WEBVIEW2_BROWSER_EXECUTABLE_FOLDER="$WEBVIEW2_DIR"
    [ -n "$WEBVIEW2_ARGS" ] && export WEBVIEW2_ADDITIONAL_BROWSER_ARGUMENTS="$WEBVIEW2_ARGS"
    local kv
    for kv in $EXTRA_ENV; do export "${kv?}"; done
}

# --- Wine / Proton kurulumu ------------------------------------------------
# install_wine <sürüm> : Kron4ek/Wine-Builds'ten amd64-wow64 derlemesini indirir ve Android
# yamasını uygular. Sürüm örnekleri: "10.0", "11.0", "proton-11.0-3".
install_wine() {
    local ver="$1" dir="$KIYAMET_HOME/wine/wine-$1-amd64-wow64"
    local file="wine-$ver-amd64-wow64.tar.xz"
    mkdir -p "$KIYAMET_HOME/wine"
    if [ ! -x "$dir/bin/wine" ]; then
        msg "Wine $ver indiriliyor (~65 MB)…"
        wget -q --show-progress -O "$KIYAMET_HOME/wine/$file" "$WINE_BUILDS_URL/$ver/$file" \
            || { rm -f "$KIYAMET_HOME/wine/$file"; warn "İndirilemedi: $WINE_BUILDS_URL/$ver/$file"; return 1; }
        tar -xf "$KIYAMET_HOME/wine/$file" -C "$KIYAMET_HOME/wine" && rm -f "$KIYAMET_HOME/wine/$file"
        [ -x "$dir/bin/wine" ] || { warn "Arşiv beklenen klasöre açılmadı: $dir"; return 1; }
    else
        msg "Wine $ver zaten kurulu."
    fi
    # Android'de /tmp yok: Wine'ın sunucu klasörünü prefix içine taşı (aynı uzunlukta yol yaması).
    python3 "$(dirname "${BASH_SOURCE[0]}")/patch_wine.py" "$dir"
}
