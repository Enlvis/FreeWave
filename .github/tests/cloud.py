"""Szuka na emulatorze muzyki z SoundCloud i sprawdza, czy gra w kolejce i w tle, oraz czy otwiera się logowanie."""
import os
own = open(os.path.join(os.path.dirname(__file__), "android.py")).read()
exec(own[:own.index('adb("install"')])

def heard(wait=40):
    for _ in range(wait):
        if sounding() and session()[0] == 3: return True
        time.sleep(1)
    return False

adb("install", "-r", sys.argv[1], timeout=300)
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
adb("shell", "settings", "put", "secure", "anr_show_background", "0")
time.sleep(45)
for name in ("Wait", "Close app"):
    if name in words(nodes()): tap(name, wait=3)
adb("shell", "am", "start", "-W", "-n", f"{PKG}/freewave.app.MainActivity")
time.sleep(6)
tap("Zaczynamy", "Get started")
tap("Polski")
tap("Rock")
tap("Gotowe")
tap("Przeglądaj")
tap("Utwór, artysta lub link", "Szukaj muzyki")
adb("shell", "input", "text", "lofi")
time.sleep(2)
adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(8)
shot("szukanie")
# Pierwszy wiersz pod nagłówkiem SoundCloud. Taki sam napis ma filtr nad wynikami.
rows = [n for n in nodes() if n.get("text")]
heads = [i for i, n in enumerate(rows) if n.get("text") == "SoundCloud"]
name = rows[heads[-1] + 1].get("text") if len(heads) > 1 and heads[-1] + 1 < len(rows) else ""
check("wyniki z SoundCloud", bool(name), f"{name} {words(nodes())[:20]}")
if name: tap(name, last=True)
check("SoundCloud gra", heard(), f"{session()}")
shot("gra")
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(15)
check("gra w tle", heard(5), f"{session()}")
before = session()[1]
adb("shell", "cmd", "media_session", "dispatch", "next")
time.sleep(4)
check("następny w tle", heard() and session()[1] != before, f"{before} -> {session()[1]}")
adb("shell", "cmd", "media_session", "dispatch", "pause")
time.sleep(2)
check("pauza", not sounding() and session()[0] == 2)
adb("shell", "cmd", "media_session", "dispatch", "play")
check("wznowienie", heard(10))
adb("shell", "cmd", "media_session", "dispatch", "pause")

adb("shell", "am", "start", "-W", "-n", f"{PKG}/freewave.app.MainActivity")
time.sleep(3)
tap("Ustawienia")
for _ in range(4):
    if "SoundCloud" in words(nodes()): break
    adb("shell", "input", "swipe", "500", "1700", "500", "900", "400")
    time.sleep(1)
tap("SoundCloud")
shot("okno")
tap("Zaloguj się")
time.sleep(15)
shot("logowanie")
top = adb("shell", "dumpsys", "activity", "activities")
check("okno logowania", "CloudLoginActivity" in top)
seen = words(nodes())
note("notice", f"na stronie logowania: {seen[:30]}")
check("strona logowania się otwiera", "Nie można otworzyć strony logowania." not in seen)
crash = [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if PKG in l]
check("bez awarii", not crash, " ".join(crash[:3]))
sys.exit(1 if failed else 0)
