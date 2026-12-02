#!/usr/bin/env python3
"""
Wine'ın sunucu klasörünü /tmp yerine prefix içine taşır (Android'de /tmp yok).

Wine (ntdll.so ve wineserver) sunucu soket klasörünü sabit olarak
"/tmp/.wine-<uid>" altında oluşturur. Bu yol aynı uzunlukta "././/.wine-<uid>"
ile değiştirilir; Wine bu yolu yalnızca WINEPREFIX klasörüne geçtikten sonra
kullandığı için sunucu klasörü "$WINEPREFIX/.wine-<uid>" olur.
Dosya boyları ve ofsetler değişmez. Tekrar çalıştırmak güvenlidir.

Kullanım: python3 patch_wine.py <wine klasörü>
"""
import os
import sys

OLD = b"/tmp/.wine-%u"
NEW = b"././/.wine-%u"
FILES = ["bin/wineserver", "lib/wine/x86_64-unix/ntdll.so", "lib/wine/i386-unix/ntdll.so"]


def main():
    if len(sys.argv) != 2:
        print(__doc__)
        return 2
    root = sys.argv[1]
    assert len(OLD) == len(NEW)
    status = 0
    for rel in FILES:
        path = os.path.join(root, rel)
        if not os.path.isfile(path):
            if "i386-unix" in rel:
                continue  # bazı derlemelerde yok
            print("[hata] bulunamadı: " + path)
            status = 1
            continue
        with open(path, "rb") as f:
            data = f.read()
        n_old, n_new = data.count(OLD), data.count(NEW)
        if n_old == 0 and n_new > 0:
            print("[tamam] zaten yamalı: " + rel)
            continue
        if n_old != 1:
            print("[hata] beklenmeyen içerik (%d eşleşme): %s" % (n_old, rel))
            status = 1
            continue
        tmp = path + ".kiyamet-tmp"
        with open(tmp, "wb") as f:
            f.write(data.replace(OLD, NEW))
        os.chmod(tmp, os.stat(path).st_mode)
        os.replace(tmp, path)
        print("[tamam] yamalandı: " + rel)
    return status


if __name__ == "__main__":
    sys.exit(main())
