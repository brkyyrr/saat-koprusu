"""Saat Koprusu APK denetimi: izinler, disari acik parcalar, surum ve imza beklenen gibi mi?
Calistir: python -X utf8 denetle.py uygulama.apk"""
import os, re, subprocess, sys
WIN = os.name == "nt"
KOK = os.environ.get("ANDROID_HOME") or os.path.join(os.environ.get("LOCALAPPDATA", ""), "Android", "Sdk")
SDK = os.path.join(KOK, "build-tools", max(os.listdir(os.path.join(KOK, "build-tools")), key=lambda s: [int(x) for x in re.findall(r"\d+", s)]))
AAPT = os.path.join(SDK, "aapt2.exe" if WIN else "aapt2")
A = "android.permission."
IZINLI = {A + x for x in """BLUETOOTH BLUETOOTH_SCAN BLUETOOTH_CONNECT WAKE_LOCK REQUEST_IGNORE_BATTERY_OPTIMIZATIONS RECEIVE_BOOT_COMPLETED
FOREGROUND_SERVICE FOREGROUND_SERVICE_CONNECTED_DEVICE FOREGROUND_SERVICE_DATA_SYNC FOREGROUND_SERVICE_SPECIAL_USE
REQUEST_COMPANION_RUN_IN_BACKGROUND REQUEST_OBSERVE_COMPANION_DEVICE_PRESENCE VIBRATE POST_NOTIFICATIONS
ACCESS_NETWORK_STATE READ_CALENDAR""".split()}   # ACCESS_NETWORK_STATE: WorkManager; baglanti var mi diye bakar, internete cikamaz. READ_CALENDAR: yalniz okur, kullanici acarsa sorulur
P = "nodomain.freeyourgadget.gadgetbridge."
# Disari acik olabilen parcalar ve neden sorun olmadiklari
ACIK = {P + "kopru.KopruActivity": "simge", P + "service.GBCompanionDeviceService": "yalniz sistem baglanir",
        P + "externalevents.BluetoothStateChangeReceiver": "sistem Bluetooth olaylari"}

def calis(*a): return subprocess.run(a, capture_output=True, text=True, encoding="utf-8", errors="replace").stdout

def main(apk):
    hata = []
    d = calis(AAPT, "dump", "badging", apk)
    paket = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", d).groups()
    print("paket:", *paket); izin = set(re.findall(r"uses-permission(?:-sdk-\d+)?: name='([^']+)'", d))
    hava = paket[0].endswith(".hava")   # eklenti: tek izni internet, tek acik parcasi yalniz ayni imzaya acilan saglayici
    izinli = {A + "INTERNET"} if hava else IZINLI
    acikolan = {"com.brkyyrr.saatkoprusu.hava.HavaSaglayici": "yalniz ayni imza"} if hava else ACIK
    fazla = {i for i in izin - izinli if not i.startswith(paket[0] + ".")}
    print("izinler:", len(izin)); [print("  ", i.replace(A, "")) for i in sorted(izin)]
    if fazla: hata.append(f"fazla izin: {fazla}")
    if "application-debuggable" in d: print("UYARI: hata ayiklama surumu")
    if A + "INTERNET" in izin and not hava: hata.append("INTERNET IZNI VAR")
    x = calis(AAPT, "dump", "xmltree", "--file", "AndroidManifest.xml", apk)
    if not hava and not re.search(r"usesPermissionFlags\S*=0x0*10000\b", x): hata.append("BLUETOOTH_SCAN 'konum icin degil' isareti yok")
    acik, et, ad, izn = set(), None, None, {}
    for s in x.splitlines():
        m = re.match(r"\s*E: (\S+)", s)
        if m: et, ad = m.group(1), None; continue
        m = re.search(r":name\(0x[0-9a-f]+\)=\"([^\"]+)\"", s)
        if m and ad is None: ad = m.group(1); continue
        if ":permission(" in s and ad: izn[ad] = re.search(r'="([^"]+)"', s).group(1)
        if et in ("activity", "activity-alias", "service", "receiver", "provider") and re.search(r":exported\(0x[0-9a-f]+\)=true", s): acik.add(ad)
    for a in sorted(acik):
        neden = acikolan.get(a) or (f"yalniz {izn[a]}" if izn.get(a, "").startswith(A) else None)
        print("  acik:", a, "-", neden or "BEKLENMEYEN")
        if not neden: hata.append(f"disari acik: {a}")
    if hava and izn.get("com.brkyyrr.saatkoprusu.hava.HavaSaglayici", izn.get(".HavaSaglayici")) != "com.brkyyrr.saatkoprusu.HAVA": hata.append("saglayici izinsiz")
    if re.search(r":allowBackup\(0x[0-9a-f]+\)=true", x) or ":allowBackup(" not in x: hata.append("yedekleme acik")
    if re.search(r":usesCleartextTraffic\(0x[0-9a-f]+\)=true", x) or ":usesCleartextTraffic(" not in x: hata.append("sifresiz baglantiya izin var")
    ortam = dict(os.environ); studio = r"C:\Program Files\Android\Android Studio\jbr"
    if WIN and os.path.isdir(studio): ortam["JAVA_HOME"] = studio
    komut = ["cmd", "/c", os.path.join(SDK, "apksigner.bat")] if WIN else [os.path.join(SDK, "apksigner")]
    c = subprocess.run(komut + ["verify", "--print-certs", apk], capture_output=True, text=True, env=ortam)
    m = re.search(r"certificate SHA-256 digest: (\w+)", c.stdout); print("imza:", m.group(1)[:16] if m else "YOK")
    if c.returncode and "--imzasiz" not in sys.argv: hata.append("imza dogrulanamadi")
    print("boyut: %.1f MB" % (os.path.getsize(apk) / 1e6)); print("\n".join(["HATA: " + h for h in hata]) or "DENETIM TAMAM"); return bool(hata)

sys.exit(main(sys.argv[1]))
