#!/usr/bin/env python3
"""
kiyamet inspect <dosya>

Bir Windows kurulum dosyasını / programını YALNIZCA OKUYARAK inceler ve
Wine altında çalıştırmak için gereken bilgileri raporlar:
  - dosya türü (PE .exe/.dll ya da MSI), mimari (32/64-bit), alt sistem
  - .NET (CLR) kullanıp kullanmadığı ve hedef çerçeve
  - içe aktarılan DLL'ler
  - kurulum paketleyicisi (Inno Setup, NSIS, WiX Burn, InstallShield, ...)
  - WebView2 / Edge izleri
  - bilinen koruma yazılımlarının adlarının geçip geçmediği (yalnızca bilgi)
Dosyada hiçbir değişiklik yapmaz.
"""
import hashlib
import os
import re
import struct
import sys

MACHINES = {0x14c: "x86 (32-bit)", 0x8664: "x64 (64-bit)", 0xaa64: "ARM64", 0x1c4: "ARMv7"}
SUBSYSTEMS = {2: "GUI (pencereli)", 3: "Konsol"}

INSTALLERS = [
    (rb"Inno Setup", "Inno Setup"),
    (rb"Nullsoft Install System|NullsoftInst", "NSIS (Nullsoft)"),
    (rb"\.wixburn", "WiX Burn paketleyici"),
    (rb"InstallShield", "InstallShield"),
    (rb"Advanced Installer", "Advanced Installer"),
    (rb"Squirrel|Update\.exe --install", "Squirrel (Electron/.NET otomatik güncelleyici)"),
    (rb"7-Zip SFX|7zS\.sfx|;!@Install@!UTF-8!", "7-Zip SFX"),
    (rb"ClickOnce|\.application\b", "ClickOnce"),
]

WEBVIEW2 = [
    rb"WebView2", rb"msedgewebview2", rb"MicrosoftEdgeWebview2Setup", rb"MicrosoftEdgeWebView2RuntimeInstaller",
    rb"EdgeUpdate", rb"F3017226-FE2A-4295-8BDF-00C3A9A7E4C5", rb"Microsoft\.Web\.WebView2", rb"CoreWebView2",
]
DOTNET = [rb"\.NETFramework,Version=v[0-9.]+", rb"\.NETCoreApp,Version=v[0-9.]+", rb"windowsdesktop-runtime", rb"dotnet-runtime"]
PROTECTIONS = [
    "XIGNCODE", "GameGuard", "nProtect", "EasyAntiCheat", "BattlEye", "Themida", "WinLicense",
    "VMProtect", "Enigma Protector", "Denuvo", "HackShield", "Wellbia", "mhyprot", "vgk.sys",
]


def find_all(data, patterns, utf16=True):
    hits = {}
    for p in patterns:
        rx = re.compile(p, re.I)
        for m in rx.finditer(data):
            hits.setdefault(m.group(0).decode("latin-1"), 0)
            hits[m.group(0).decode("latin-1")] += 1
        if utf16:
            # UTF-16LE ("W\0e\0b\0...") karşılığı; düz metin desenlerde işe yarar
            raw = p.decode("latin-1")
            if re.fullmatch(r"[A-Za-z0-9 \-_.]+", raw.replace("\\.", ".").replace("\\b", "")):
                needle = raw.replace("\\.", ".").replace("\\b", "").encode("utf-16-le")
                c = data.count(needle)
                if c:
                    hits[raw.replace("\\.", ".").replace("\\b", "") + " (UTF-16)"] = c
    return hits


def rva_to_off(rva, sections):
    for va, vsize, raw, rsize in sections:
        if va <= rva < va + max(vsize, rsize):
            return rva - va + raw
    return None


def read_cstr(data, off, limit=256):
    end = data.find(b"\0", off, off + limit)
    return data[off:end].decode("latin-1") if end > off else ""


def parse_pe(data):
    info = {}
    if data[:2] != b"MZ":
        return None
    pe = struct.unpack_from("<I", data, 0x3C)[0]
    if data[pe:pe + 4] != b"PE\0\0":
        return None
    machine, nsec, _, _, _, opt_size, chars = struct.unpack_from("<HHIIIHH", data, pe + 4)
    opt = pe + 24
    magic = struct.unpack_from("<H", data, opt)[0]
    is64 = magic == 0x20B
    info["mimari"] = MACHINES.get(machine, hex(machine))
    info["dll"] = bool(chars & 0x2000)
    subsystem = struct.unpack_from("<H", data, opt + 68)[0]
    info["alt_sistem"] = SUBSYSTEMS.get(subsystem, str(subsystem))
    dd_off = opt + (112 if is64 else 96)
    ndd = struct.unpack_from("<I", data, dd_off - 4)[0]
    dirs = [struct.unpack_from("<II", data, dd_off + 8 * i) for i in range(min(ndd, 16))]
    sec_off = opt + opt_size
    sections = []
    names = []
    for i in range(nsec):
        name, vsize, va, rsize, raw = struct.unpack_from("<8sIIII", data, sec_off + 40 * i)
        sections.append((va, vsize, raw, rsize))
        names.append(name.rstrip(b"\0").decode("latin-1"))
    info["bolumler"] = names
    last_end = max((raw + rsize for _, _, raw, rsize in sections), default=0)
    info["ek_veri_mb"] = round(max(0, len(data) - last_end) / 1048576, 1)

    imports = []
    if len(dirs) > 1 and dirs[1][0]:
        off = rva_to_off(dirs[1][0], sections)
        while off is not None and off + 20 <= len(data):
            ilt, _, _, name_rva, iat = struct.unpack_from("<IIIII", data, off)
            if not (ilt or name_rva or iat):
                break
            noff = rva_to_off(name_rva, sections)
            if noff is not None:
                imports.append(read_cstr(data, noff))
            off += 20
    info["ice_aktarilan_dll"] = imports
    info["dotnet_clr"] = len(dirs) > 14 and dirs[14][0] != 0
    return info


def main():
    if len(sys.argv) != 2:
        print("Kullanım: kiyamet inspect <dosya>")
        return 2
    path = sys.argv[1]
    with open(path, "rb") as f:
        data = f.read()

    print("=" * 60)
    print("Dosya : " + os.path.basename(path))
    print("Boyut : %.1f MB" % (len(data) / 1048576))
    print("SHA256: " + hashlib.sha256(data).hexdigest())
    print("=" * 60)

    if data[:8] == bytes.fromhex("D0CF11E0A1B11AE1"):
        print("Tür   : MSI / OLE bileşik dosya (Windows Installer paketi)")
        pe = None
    else:
        pe = parse_pe(data)
        if pe is None:
            print("Tür   : Tanınmadı (PE ya da MSI değil)")
        else:
            print("Tür   : PE " + ("DLL" if pe["dll"] else "EXE"))
            print("Mimari: " + pe["mimari"])
            print("Arayüz: " + pe["alt_sistem"])
            print(".NET  : " + ("EVET (CLR başlığı var)" if pe["dotnet_clr"] else "hayır"))
            print("Bölümler: " + ", ".join(pe["bolumler"]))
            if pe["ek_veri_mb"] > 0.1:
                print("Ek veri (overlay): %.1f MB  -> içinde sıkıştırılmış dosyalar olabilir" % pe["ek_veri_mb"])
            print("İçe aktarılan DLL'ler: " + ", ".join(pe["ice_aktarilan_dll"]))

    print()
    inst = [label for rx, label in INSTALLERS if re.search(rx, data)]
    print("Kurulum paketleyicisi: " + (", ".join(inst) if inst else "tespit edilmedi"))
    if inst:
        print("  Not: paketin içindeki launcher sıkıştırılmış olabilir; WebView2/.NET izleri")
        print("  ancak kurulumdan sonra launcher'ın kendisi incelenince kesinleşir.")

    print()
    wv = find_all(data, WEBVIEW2)
    print("WebView2 / Edge izleri: " + (", ".join("%s×%d" % kv for kv in wv.items()) if wv else "yok"))
    dn = find_all(data, DOTNET, utf16=False)
    print(".NET hedef/çalışma zamanı izleri: " + (", ".join("%s×%d" % kv for kv in dn.items()) if dn else "yok"))

    print()
    prot = []
    for name in PROTECTIONS:
        if name.encode() in data or name.encode("utf-16-le") in data:
            prot.append(name)
    print("Bilinen koruma yazılımı adları: " + (", ".join(prot) if prot else "geçmiyor"))
    if prot:
        print("  UYARI: Bu korumalara dokunulmaz. Wine altında çalışmazlarsa durup raporlanacak.")
    print()
    print("Bu raporu kopyalayıp gönderebilirsiniz (log: ~/kiyamet-logs/).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
