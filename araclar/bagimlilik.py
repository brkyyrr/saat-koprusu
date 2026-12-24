"""Telefona kurulan sürümün içindeki bütün kütüphaneleri listeler (CycloneDX): python araclar/bagimlilik.py cikti.cdx.json"""
import json, os, re, subprocess, sys
KOK = os.path.dirname(os.path.dirname(os.path.abspath(__file__))); G = os.path.join(KOK, "gradlew.bat" if os.name == "nt" else "gradlew"); S = set()
for modul, ad in (("app", "kopruReleaseRuntimeClasspath"), ("hava", "releaseRuntimeClasspath")):
    r = subprocess.run([G, f":{modul}:dependencies", "--configuration", ad, "-q", "--console=plain"], cwd=KOK, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if r.returncode: sys.exit(r.stderr[-2000:])
    for m in re.finditer(r"--- ([\w.\-]+):([\w.\-]+):(?:\{[^}]*\} -> )?([\w.\-+]+)(?: -> ([\w.\-+]+))?", r.stdout): S.add((m[1], m[2], m[4] or m[3]))
if len(S) < 50: sys.exit("liste eksik: %d" % len(S))
json.dump({"bomFormat": "CycloneDX", "specVersion": "1.5", "version": 1, "components": [
    {"type": "library", "group": g, "name": a, "version": v, "purl": f"pkg:maven/{g}/{a}@{v}"} for g, a, v in sorted(S)]}, open(sys.argv[1], "w"), indent=1)
print(len(S), "kütüphane")
