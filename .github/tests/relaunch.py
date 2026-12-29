"""Uruchamia aplikację, puszcza muzykę, zamyka ją na kilka sposobów i sprawdza, czy za każdym razem wstaje ponownie."""
import re, subprocess, sys, time, xml.etree.ElementTree as X

PKG = "app.freewave.music"
failed = []

def adb(*a, timeout=60):
    try:
        return subprocess.run(["adb", *a], capture_output=True, text=True, errors="replace", timeout=timeout).stdout
    except subprocess.TimeoutExpired:
        return ""

def note(kind, text):
    print(f"::{kind}::{text}".replace("\n", " | "), flush=True)

def nodes():
    for _ in range(4):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        raw = adb("shell", "cat", "/sdcard/ui.xml")
        if "<hierarchy" in raw:
            return list(X.fromstring(raw[raw.index("<hierarchy"):raw.rindex(">") + 1]).iter("node"))
        time.sleep(1)
    return []

def words(all_nodes):
    return [w for n in all_nodes for w in (n.get("text"), n.get("content-desc")) if w]

def tap(*names, wait=25):
    end = time.time() + wait
    while time.time() < end:
        hits = [n for n in nodes() if n.get("text") in names or n.get("content-desc") in names]
        if hits:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", hits[0].get("bounds")))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            time.sleep(1.5)
            return True
        time.sleep(1)
    note("warning", f"Brak przycisku {names}. Widać: {words(nodes())[:30]}")
    return False

def icon():
    """To samo, co dotknięcie ikony na pulpicie."""
    adb("shell", "monkey", "-p", PKG, "-c", "android.intent.category.LAUNCHER", "1")

def opens(name):
    icon()
    time.sleep(9)
    front = [l.strip() for l in adb("shell", "dumpsys", "activity", "activities").splitlines() if "ResumedActivity" in l]
    on_top = any(PKG in l for l in front)
    own = [n for n in nodes() if n.get("package") == PKG]
    seen = words(own)
    crash = [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if l.strip()]
    ok = on_top and len(seen) > 2 and not crash
    note("notice" if ok else "error", f"{'OK' if ok else 'BŁĄD'}: {name}; na wierzchu {on_top}, widać {seen[:8]}")
    if crash:
        note("error", "AWARIA " + " ".join(l.split(": ", 1)[-1] for l in crash[:30])[:1800])
        adb("logcat", "-b", "crash", "-c")
    if not ok:
        failed.append(name)

adb("install", "-r", sys.argv[1], timeout=300)
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
adb("shell", "settings", "put", "secure", "anr_show_background", "0")
time.sleep(45)
for name in ("Wait", "Close app"):
    if name in words(nodes()): tap(name, wait=3)
adb("logcat", "-b", "all", "-c")
opens("pierwsze uruchomienie")
tap("Zaczynamy", "Get started")
tap("Polski")
tap("Rock", wait=10)
tap("Gotowe", "Pomiń")
tap("Odtwórz", wait=60)
time.sleep(12)

adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(5)
opens("powrót po wyjściu na pulpit")
for _ in range(3):
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(1.5)
time.sleep(3)
opens("po przycisku Wstecz")
adb("shell", "input", "keyevent", "KEYCODE_APP_SWITCH")
time.sleep(3)
adb("shell", "input", "swipe", "540", "1300", "540", "100", "150")
time.sleep(5)
note("notice", f"po zamknięciu z listy ostatnich proces: {adb('shell', 'pidof', PKG).strip() or 'brak'}")
opens("po usunięciu z ostatnich, gdy grała muzyka")
tap("Odtwórz", wait=20)
time.sleep(8)
tap("Pauza", wait=8)
adb("shell", "input", "keyevent", "KEYCODE_APP_SWITCH")
time.sleep(3)
adb("shell", "input", "swipe", "540", "1300", "540", "100", "150")
time.sleep(5)
opens("po usunięciu z ostatnich na pauzie")
adb("shell", "am", "force-stop", PKG)
time.sleep(3)
opens("po wymuszonym zatrzymaniu")
adb("shell", "am", "force-stop", PKG)
time.sleep(3)
opens("trzecie uruchomienie")
sys.exit(1 if failed else 0)
