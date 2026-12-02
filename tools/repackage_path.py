#!/usr/bin/env python3
"""
Winlator'ın derlenmiş varlıklarındaki (assets/*.tzst) sabit uygulama yolunu
yeni paket adına çevirir: /data/data/com.winlator -> /data/data/<yeni_paket>

Yeni paket adı eskisinden uzun olamaz. Kısa ise:
  * NUL içeren (ikili/ELF) dosyalarda: C dizesi yerinde yazılır, kalan baytlar
    NUL ile doldurulur; böylece dosya boyu ve ofsetler değişmez.
  * Metin dosyalarında: düz değiştirme yapılır.
  * Sembolik bağlantı hedefleri de güncellenir.

Kullanım: python3 tools/repackage_path.py com.winlator com.kiyamet android/app/src/main/assets
Gereksinim: pip install zstandard
"""
import io, os, sys, tarfile
import zstandard

def patch_binary(data, old, new):
    d = bytearray(data)
    i = d.find(old)
    while i != -1:
        end = d.find(b'\0', i)
        if end == -1 or end - i > 8192:
            raise ValueError("NUL ile bitmeyen ikili dize, ofset %d" % i)
        seg = bytes(d[i:end])
        rep = seg.replace(old, new)
        d[i:end] = rep + b'\0' * (len(seg) - len(rep))
        i = d.find(old, end)
    return bytes(d)

def patch_bytes(data, old, new):
    if old not in data: return data, False
    if b'\0' in data: return patch_binary(data, old, new), True
    return data.replace(old, new), True

def process_tzst(path, old, new):
    with open(path, 'rb') as f:
        raw = zstandard.ZstdDecompressor().stream_reader(f).read()
    src = tarfile.open(fileobj=io.BytesIO(raw), mode='r:')
    out = io.BytesIO()
    dst = tarfile.open(fileobj=out, mode='w:', format=src.format if src.format is not None else tarfile.GNU_FORMAT)
    changed = 0
    for m in src.getmembers():
        if (m.issym() or m.islnk()) and old.decode() in m.linkname:
            m.linkname = m.linkname.replace(old.decode(), new.decode()); changed += 1
        if m.isfile():
            data = src.extractfile(m).read()
            data, c = patch_bytes(data, old, new)
            changed += c
            m.size = len(data)
            dst.addfile(m, io.BytesIO(data))
        else:
            dst.addfile(m)
    dst.close()
    if not changed: return 0
    comp = zstandard.ZstdCompressor(level=19, threads=-1).compress(out.getvalue())
    with open(path, 'wb') as f: f.write(comp)
    return changed

def main():
    old_pkg, new_pkg, root = sys.argv[1], sys.argv[2], sys.argv[3]
    if len(new_pkg) > len(old_pkg): sys.exit("Yeni paket adı eskisinden uzun olamaz")
    old = ('/data/data/' + old_pkg).encode(); new = ('/data/data/' + new_pkg).encode()
    for r, _, fs in os.walk(root):
        for fn in sorted(fs):
            p = os.path.join(r, fn)
            if p.endswith('.tzst'):
                n = process_tzst(p, old, new)
                if n: print("%-50s %d değişiklik" % (p, n))
            else:
                d = open(p, 'rb').read()
                d2, c = patch_bytes(d, old, new)
                if c:
                    open(p, 'wb').write(d2); print("%-50s değişti" % p)

if __name__ == '__main__':
    main()
