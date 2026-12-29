"""Przechodzi aplikację na emulatorze jak człowiek i sprawdza granie w tle oraz YouTube."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as X

PKG = "app.freewave.music"
failed = []

def adb(*a, timeout=60):
    return subprocess.run(["adb", *a], capture_output=True, text=True, timeout=timeout).stdout

def note(kind, text):
    print(f"::{kind}::{text}".replace("\n", " | "), flush=True)

def nodes():
    for _ in range(4):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        raw = adb("shell", "cat", "/sdcard/ui.xml")
        if "<hierarchy" in raw:
            return list(X.fromstring(raw[raw.index("<hierarchy"):raw.rindex(">") + 1]).iter("node"))
        time.sleep(1)
    return []

def words(all_nodes):
    return [w for n in all_nodes for w in (n.get("text"), n.get("content-desc")) if w]

def tap(*names, wait=25, last=False):
    end = time.time() + wait
    while time.time() < end:
        hits = [n for n in nodes() if n.get("text") in names or n.get("content-desc") in names]
        if hits:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", hits[-1 if last else 0].get("bounds")))
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            time.sleep(1.5)
            return True
        time.sleep(1)
    note("warning", f"Brak przycisku {names}. Widać: {words(nodes())[:40]}")
    return False

def session():
    """Stan i pozycja z systemu, tak jak widzi je ekran blokady."""
    raw = adb("shell", "dumpsys", "media_session")
    at = raw.find(f"package={PKG}")
    part = raw[at:at + 2500]
    state = re.search(r"state=PlaybackState \{state=(?:\w+\()?(\d+)", part)
    title = re.search(r"description=(.*)", part)
    return (int(state.group(1)) if state else None), (title.group(1).strip() if title else "")

def sounding():
    """Czy system faktycznie odtwarza dźwięk aplikacji."""
    uid = re.search(r"uid:(\d+)", adb("shell", "cmd", "package", "list", "packages", "-U", PKG)).group(1)
    return any(f"u/pid:{uid}/" in l and "state:started" in l for l in adb("shell", "dumpsys", "audio").splitlines())

def shot(name):
    os.makedirs("shots", exist_ok=True)
    with open(f"shots/{name}.png", "wb") as f:
        f.write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout)

def browser(film):
    """Ta sama strona w zwykłym Chrome na tej maszynie. Pokazuje, czy odmowa YouTube zależy od aplikacji, czy od adresu serwerowni."""
    text = open("src/commonMain/kotlin/Tube.kt", encoding="utf-8").read()
    page = re.search(r'fun page\(site:String\)="""(.*?)"""', text, re.S).group(1).replace("$site", "http://localhost:8099")
    os.makedirs("site", exist_ok=True)
    with open("site/index.html", "w", encoding="utf-8") as f:
        f.write(page.replace("</body>", f"<script>go('{film}',1);p2=setInterval(()=>document.title=look(),500)</script></body>"))
    server = subprocess.Popen([sys.executable, "-m", "http.server", "8099", "--directory", "site"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(2)
    try:
        out = subprocess.run(["google-chrome", "--headless=new", "--no-sandbox", "--autoplay-policy=no-user-gesture-required", "--timeout=15000",
            "--virtual-time-budget=20000", "--dump-dom", "http://localhost:8099/"], capture_output=True, text=True, timeout=90).stdout
        return re.findall(r"<title>(.*?)</title>", out)[:1]
    except Exception as e:
        return repr(e)[:200]
    finally:
        server.terminate()

def check(name, ok, more=""):
    note("notice" if ok else "error", f"{'OK' if ok else 'BŁĄD'}: {name} {more}")
    if not ok:
        failed.append(name)

adb("install", "-r", sys.argv[1], timeout=300)
adb("logcat", "-c")
# Świeży emulator jest tak wolny, że pulpit zgłasza zawieszenie i zasłania aplikację.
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
check("pierwsze uruchomienie", tap("Odtwórz", wait=60))
for _ in range(20):
    if sounding(): break
    time.sleep(1)
state, title = session()
check("muzyka gra", sounding() and state == 3, f"stan {state}, {title}")

adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(20)
check("gra po wyjściu na pulpit", sounding(), f"stan {session()[0]}")
service = adb("shell", "dumpsys", "activity", "services", PKG)
check("usługa pierwszoplanowa", "isForeground=true" in service)
check("powiadomienie", PKG in adb("shell", "dumpsys", "notification", "--noredact"))

adb("shell", "input", "keyevent", "KEYCODE_SLEEP")
time.sleep(25)
check("gra przy zgaszonym ekranie", sounding(), f"stan {session()[0]}")
before = session()[1]
adb("shell", "cmd", "media_session", "dispatch", "next")
time.sleep(12)
after = session()[1]
check("następny z ekranu blokady", after != before and sounding(), f"{before} -> {after}")
adb("shell", "cmd", "media_session", "dispatch", "pause")
time.sleep(2)
check("pauza z ekranu blokady", not sounding() and session()[0] == 2)
adb("shell", "cmd", "media_session", "dispatch", "play")
time.sleep(4)
check("wznowienie z ekranu blokady", sounding())

adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
adb("shell", "wm", "dismiss-keyguard")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/freewave.app.MainActivity")
time.sleep(3)
tap("Przeglądaj")
tap("Utwór, artysta lub link YouTube")
note("notice", f"Ten sam film w Chrome na serwerze: {browser('M7lc1UVf-VE')}")
good = False
for film in ("jNQXAc9IVRw", "M7lc1UVf-VE", "aqz-KE-bpKQ"):
    adb("shell", "input", "text", "https://youtu.be/" + film)
    time.sleep(6)
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(2)
    tap("Odtwórz")
    time.sleep(18)
    seen = words(nodes())
    good = sounding()
    note("notice", f"YouTube {film}: dźwięk {good}, widać {seen[4:22]}")
    shot("youtube-" + film)
    if good: break
    tap("Wyczyść")
    tap("Utwór, artysta lub link YouTube", "Szukaj muzyki")
check("YouTube gra w odtwarzaczu", good)
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(5)
check("YouTube milknie w tle", not sounding())

adb("shell", "am", "start", "-W", "-n", f"{PKG}/freewave.app.MainActivity")
time.sleep(3)
if "mInputShown=true" in adb("shell", "dumpsys", "input_method"): adb("shell", "input", "keyevent", "KEYCODE_BACK")
time.sleep(1)
tap("Biblioteka", last=True)
shot("biblioteka")
tap("Słuchaj razem")
tap("Załóż pokój")
time.sleep(12)
seen = words(nodes())
code = next((w for w in seen if re.fullmatch(r"[A-Z2-9]{4}-[A-Z2-9]{4}", w)), "")
shot("pokoj")
check("pokój łączy się z przekaźnikami", bool(code) and not any("Łączę" in w or "Brak połączenia" in w for w in seen), f"{code} {seen[:12]}")
tap("Zamknij")
tap("Dodaj muzykę")
tap("Allow", "Zezwól", wait=8)
time.sleep(3)
seen = words(nodes())
shot("pliki")
check("własne okno plików", "Z systemu" in seen, str(seen[:14]))

crash = [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if l.strip()]
check("bez awarii", not any(PKG in l for l in crash), " ".join(crash[:12])[:900])
sys.exit(1 if failed else 0)
