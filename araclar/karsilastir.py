"""Yayımlanan APK, bu kaynaktan derlenenle aynı mı? İmza dışındaki her dosyanın içeriği karşılaştırılır.
python karsilastir.py yayin_klasoru derlenen1.apk [derlenen2.apk ...]"""
import glob, os, re, sys, zipfile
def oku(p):
    z = zipfile.ZipFile(p); return {n: z.read(n) for n in z.namelist() if not re.match(r"META-INF/[^/]+\.(RSA|SF|MF|EC|DSA)$", n)}
fark = 0
for d in sys.argv[2:]:
    ad = "SaatKoprusuHava-*.apk" if "hava" in os.path.basename(d) else "SaatKoprusu-*.apk"
    y = glob.glob(os.path.join(sys.argv[1], ad)); a, b = oku(y[0]), oku(d)
    f = sorted(n for n in a.keys() | b.keys() if a.get(n) != b.get(n)); fark += len(f)
    print(f"{os.path.basename(y[0])}: {len(a)} dosya,", "hepsi aynı" if not f else f"{len(f)} farklı: " + ", ".join(f[:12]))
print("AYNI" if not fark else "FARKLI (son sürümden sonra kod değiştiyse beklenir)")
