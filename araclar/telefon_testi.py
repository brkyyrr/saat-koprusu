"""Telefonda kurulu Saat Köprüsü'ne dışarıdan, yetkisiz bir uygulama gibi saldırır ve her kapının kapalı olduğunu sınar.
Çalıştır: python -X utf8 araclar/telefon_testi.py [telefon_seri_no]   (USB hata ayıklama açık olmalı, veri silmez)"""
import os, re, subprocess, sys, time
P, H, G = "com.brkyyrr.saatkoprusu", "com.brkyyrr.saatkoprusu.hava", "nodomain.freeyourgadget.gadgetbridge"
ADB = next((y for y in (os.path.join(os.environ.get("ANDROID_HOME") or os.path.join(os.environ.get("LOCALAPPDATA", ""), "Android", "Sdk"), "platform-tools", a)
                        for a in ("adb.exe", "adb")) if os.path.exists(y)), "adb")
KIM = ["-s", sys.argv[1]] if len(sys.argv) > 1 else []
def sh(k):
    r = subprocess.run([ADB, *KIM, "shell", k], capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=60, stdin=subprocess.DEVNULL)
    return r.stdout + r.stderr
def pid(): return sh(f"pidof {P}").strip()
hata = 0
def sonuc(ad, tamam, ek=""):
    global hata; hata += not tamam; print(("GEÇTİ   " if tamam else "KALDI   ") + ad + (f"  ({ek})" if ek else ""))

paket = sh(f"dumpsys package {P}"); hava = sh(f"dumpsys package {H}")
if "versionName=" not in paket: sys.exit("Saat Köprüsü bu telefonda kurulu değil")
print("Sürüm", re.search(r"versionName=(\S+)", paket)[1], "| Android", sh("getprop ro.build.version.release").strip())

# 1. İzinler
izin = set(re.findall(r"^\s+(android\.permission\.\w+)", paket.split("requested permissions:")[1].split("install permissions:")[0], re.M))
for ad, x in (("internet", "INTERNET"), ("konum", "ACCESS_FINE_LOCATION"), ("rehber", "READ_CONTACTS"), ("SMS okuma", "READ_SMS"), ("arama kaydı", "READ_CALL_LOG"), ("mikrofon", "RECORD_AUDIO"), ("kamera", "CAMERA")):
    sonuc(f"{ad} izni istemiyor", "android.permission." + x not in izin)
sonuc("başkası hata ayıklayıcı bağlayamaz", "not debuggable" in sh(f"run-as {P} id"))
sonuc("bilgisayara yedek alınamaz", "ALLOW_BACKUP" not in re.search(r"^\s+flags=\[(.*?)\]", paket, re.M)[1])

# 2. İç ekranları ve servisleri dışarıdan açma
sh(f"am start -n {P}/{G}.kopru.KopruActivity"); time.sleep(4)
for ad, c in (("veri ekranı", "activities.ControlCenterv2"), ("veri yönetimi", "activities.DataManagementActivity"), ("kadran yükleme", "activities.install.FileInstallerActivity"),
              ("kadran listesi", "kopru.KadranlarActivity"), ("antrenman sayacı", "kopru.AntrenmanActivity"), ("ilaç ve su", "kopru.HatirlatmaActivity"), ("bilekten müzik", "kopru.BilekMuzikActivity"), ("sağlık ve uyku", "kopru.SaglikActivity"), ("hata ayıklama ekranı", "activities.debug.DebugActivityV2")):
    c_ = sh(f"am start -n {P}/{G}.{c}"); sonuc(f"dışarıdan açılamıyor: {ad}", "Permission Denial" in c_ or "does not exist" in c_)
c_ = sh(f"am start-foreground-service -n {P}/{G}.service.DeviceCommunicationService -a {G}.devices.action.disconnect")
sonuc("saatle konuşan servise komut verilemiyor", "Requires permission" in c_ or "Permission Denial" in c_ or "not exported" in c_)
r = sh(f"content query --uri content://{P}.screenshot_provider/ 2>&1; content read --uri content://{P}.screenshot_provider/x")
sonuc("dosya sağlayıcısı okunamıyor", "SecurityException" in r or "Could not find provider" in r)

# 3. Hava eklentisi: internete çıkan tek parça
if "versionName=" in hava:
    sonuc("hava eklentisi yabancıya cevap vermiyor", "requires com.brkyyrr.saatkoprusu.HAVA" in sh(f"content call --uri content://{H} --method veri"))
    sonuc("eklentinin tek izni internet", set(re.findall(r"^\s+(android\.permission\.\w+)", hava, re.M)) <= {"android.permission.INTERNET"})
    sonuc("eklenti izni yalnız aynı imzaya verilir", re.search(r"com\.brkyyrr\.saatkoprusu\.HAVA[^\n]*prot=signature|prot=signature", paket) is not None)

# 4. Sahte komutlar: çalışırken açılan alıcılar arasında sistem olayları dışında korumasız kapı var mı?
sistem = ("android.", "com.android.")
kapi, izinli, icinde = [], False, False
for s in sh("dumpsys activity broadcasts").splitlines():
    if "Receiver Resolver Table" in s: break
    if "ReceiverList{" in s: icinde = f" {P}/" in s
    elif icinde and "Filter #" in s: grup = []; kapi.append([grup, False])
    elif icinde and "Action: " in s: grup.append(s.split('"')[1])
    elif icinde and ("requiredPermission=" in s or "exported=false" in s): kapi[-1][1] = True
acik = sorted({a for g, k in kapi if not k for a in g if not a.startswith(sistem)})
sonuc(f"korumasız komut kapısı yok, {len(kapi)} alıcı incelendi", bool(kapi) and not acik, ", ".join(acik))
once = pid(); sh("logcat -c")
for a in ("command.TRIGGER_DATABASE_EXPORT", "command.TRIGGER_ZIP_EXPORT", "command.DEBUG_SEND_NOTIFICATION", "command.DEBUG_INCOMING_CALL", "command.SET_ALARM", "action.SET_DEVICE_SETTING",
          "action.SET_GLOBAL_SETTING", "BLUETOOTH_DISCONNECT", "ACTION_GENERIC_WEATHER"): sh(f"am broadcast -a {G}.{a} -p {P} --es device 00:00:00:00:00:00 --es WeatherJson '{{'")
sh(f"am broadcast -a GB_RECONNECT -p {P}")

# 5. Bozuk veriyle çökertme
for ek in ("--es x " + "A" * 20000, "--ei kadran -1", "--esa kadran a,b", "-d content://yok/x", "-a android.intent.action.VIEW -d file:///data/x -t application/zip"):
    sh(f"am start -n {P}/{G}.kopru.KopruActivity {ek}")
time.sleep(3)
sonuc("sahte komut ve bozuk veri uygulamayı çökertmedi", bool(once) and pid() == once and P not in sh("logcat -d -b crash"))
gunluk = sh(f"logcat -d --pid={once}") if once else ""
sonuc("günlükte anahtar yok", not re.search(r"session.?key|secret.?key|auth.?key", gunluk, re.I))
print("SONUÇ:", "bütün denemeler geçti" if not hata else f"{hata} deneme kaldı"); sys.exit(bool(hata))
