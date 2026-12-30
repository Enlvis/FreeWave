"""Sprawdza na emulatorze korektor, wyłącznik czasowy, kopię zapasową i import playlisty."""
import json, os, re, subprocess, sys, time, xml.etree.ElementTree as X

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

def welcome():
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/freewave.app.MainActivity")
    time.sleep(6)
    tap("Zaczynamy", "Get started")
    tap("Polski")
    tap("Rock")
    tap("Gotowe")

def settings():
    tap("Biblioteka", last=True)
    tap("Ustawienia")

def pick(name):
    """Wskazuje plik w systemowym oknie. Bywa, że trzeba najpierw wejść do folderu Pobrane."""
    if not tap(name, wait=12):
        tap("Show roots")
        tap("Downloads", last=True)
        tap(name)
    time.sleep(3)

def seen(part, wait=25):
    end = time.time() + wait
    while time.time() < end:
        found = next((w for w in words(nodes()) if part in w), "")
        if found: return found
        time.sleep(1)
    return ""

def check(name, ok, more=""):
    note("notice" if ok else "error", f"{'OK' if ok else 'BŁĄD'}: {name} {more}")
    if not ok:
        failed.append(name)

adb("install", "-r", sys.argv[1], timeout=300)
adb("root")
time.sleep(5)
adb("wait-for-device")
adb("shell", "settings", "put", "global", "auto_time", "0")
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
adb("shell", "settings", "put", "secure", "anr_show_background", "0")
time.sleep(45)
for name in ("Wait", "Close app"):
    if name in words(nodes()): tap(name, wait=3)
adb("logcat", "-b", "all", "-c")
welcome()
tap("Odtwórz", wait=60)
for _ in range(20):
    if sounding(): break
    time.sleep(1)
check("muzyka gra", sounding(), session()[1])

settings()
shot("ustawienia")
tap("Korektor")
tap("Więcej basu")
time.sleep(3)
effects = adb("shell", "dumpsys", "media.audio_flinger")
names = sorted(set(re.findall(r"- name: (.*)", effects)))
shot("korektor")
check("korektor podpięty do muzyki", any("equal" in n.lower() for n in names) and sounding(), str(names))
adb("shell", "cmd", "media_session", "dispatch", "next")
time.sleep(12)
check("następny utwór gra z korektorem", sounding() and "qualizer" in adb("shell", "dumpsys", "media.audio_flinger"), session()[1])
tap("Wróć")

def masks():
    """Układy kanałów, w których gra teraz aplikacja. 3F to 5.1, a 3 to stereo."""
    pid = adb("shell", "pidof", PKG).strip()
    all_rows = adb("shell", "dumpsys", "media.audio_flinger").splitlines()
    rows = [l for l in all_rows if re.search(rf"\byes\s+{pid}\b", l)]
    found = {m.upper().lstrip("0") for l in rows for m in re.findall(r"\b0{4,7}[0-9A-Fa-f]{1,4}\b", l)} & {"3", "3F", "63F"}
    if not found: note("warning", f"tory {pid}: {rows[:3]} {[l for l in all_rows if pid in l or 'mask' in l][:12]}")
    return found

tap("Dźwięk przestrzenny")
tap("Włączony")
time.sleep(4)
shot("przestrzenny")
check("dźwięk przestrzenny w słuchawkach gra", sounding(), session()[1])
tap("5.1")
time.sleep(8)
check("5.1 gra na sześciu kanałach", sounding() and "3F" in masks(), str(masks()))
adb("shell", "cmd", "media_session", "dispatch", "next")
time.sleep(12)
check("następny utwór gra w 5.1", sounding(), session()[1])
tap("Słuchawki")
time.sleep(8)
check("powrót na słuchawki", sounding() and masks() == {"3"}, str(masks()))
tap("Wróć")

tap("Wyłącznik czasowy")
tap("15 min")
time.sleep(2)
shot("wylacznik")
check("wyłącznik odlicza", any(re.fullmatch(r"1[45]:\d\d", w) for w in words(nodes())))
now = int(adb("shell", "date", "+%s").strip())
adb("shell", "date", f"@{now + 835}")
adb("shell", "input", "keyevent", "KEYCODE_SLEEP")
time.sleep(20)
check("przed czasem jeszcze gra", sounding())
time.sleep(50)
check("po czasie milknie przy zgaszonym ekranie", not sounding(), f"stan {session()[0]}")
adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
adb("shell", "wm", "dismiss-keyguard")
adb("shell", "am", "start", "-W", "-n", f"{PKG}/freewave.app.MainActivity")
time.sleep(3)
check("wyłącznik zdjęty", bool(seen("Wybierz, kiedy muzyka")))
tap("Wróć")

tap("Kopia zapasowa")
shot("kopia")
tap("Zapisz kopię")
tap("SAVE", "Save", "Zapisz")
check("kopia zapisana", bool(seen("Kopia zapisana")))
copy = "/sdcard/Download/FreeWave-kopia.json"
try: data = json.loads(adb("shell", "cat", copy))
except ValueError: data = {}
guests = data.get("guests", [])
check("kopia jest poprawna", data.get("backup") == 1 and data.get("tuned") is True and len(guests) > 0, str(list(data)))
tap("Zamknij")

song = guests[0] if guests else ["", "", ""]
cell = lambda text: '"' + text.replace('"', '""') + '"'
with open("Trasa.csv", "w", encoding="utf-8") as f:
    f.write("Track name,Artist name\n" + f"{cell(song[1])},{cell(song[2])}\n" + "Nie ma takiej piosenki 8412,Nikt Taki\n")
adb("push", "Trasa.csv", "/sdcard/Download/Trasa.csv")
tap("Import playlisty")
tap("Wybierz plik")
pick("Trasa.csv")
result = seen("Znalezione utwory", 60)
shot("import")
check("import znajduje utwór", "1 / 2" in result, f"{result}, szukany {song[1:3]}")
tap("Pokaż")
time.sleep(3)
shot("playlista")
check("playlista otwarta", song[1] in words(nodes()), str(words(nodes())[:12]))
tap("Wróć")
settings()
tap("Kopia zapasowa")
adb("shell", "rm", copy)
tap("Zapisz kopię")
tap("SAVE", "Save", "Zapisz")
seen("Kopia zapisana")

adb("shell", "pm", "clear", PKG)
time.sleep(3)
welcome()
settings()
tap("Kopia zapasowa")
tap("Przywróć")
pick("FreeWave-kopia.json")
result = seen("Przywrócono")
shot("przywrocona")
check("kopia przywrócona po wyczyszczeniu", "1 playlista" in result, result)
tap("Zamknij")
check("korektor wrócił z kopii", "Więcej basu" in words(nodes()))
tap("Wróć")
tap("Playlisty")
check("playlista wróciła", bool(seen("Trasa", 10)))

crash = [l for l in adb("logcat", "-d", "-b", "crash").splitlines() if l.strip()]
check("bez awarii", not any(PKG in l for l in crash), " ".join(crash[:12])[:900])
sys.exit(1 if failed else 0)
