"""Spis plików wydania dla automatycznych aktualizacji: python latest.py <folder> <wersja> <numer builda> <tak|nie: stały klucz Androida>"""
import hashlib, json, pathlib, sys

folder, version, build, signed = pathlib.Path(sys.argv[1]), sys.argv[2], int(sys.argv[3]), sys.argv[4] == "tak"
names = {"windows": "windows.exe", "linux": "linux.deb", "mac-apple-silicon": "mac-apple-silicon.dmg", "mac-intel": "mac-intel.dmg", "ios": "unsigned.ipa"}
# Bez stałego klucza każdy APK ma inny podpis i telefon odrzuciłby aktualizację.
if signed:
    names |= {"android": "telefon-tablet.apk", "tv": "telewizor.apk"}
files = {}
for kind, end in names.items():
    path = folder / f"FreeWave-{version}-{end}"
    if path.exists():
        files[kind] = {"url": f"https://github.com/Enlvis/FreeWave/releases/download/v{version}/{path.name}", "sha256": hashlib.sha256(path.read_bytes()).hexdigest()}
(folder / "latest.json").write_text(json.dumps({"build": build, "version": version.replace("-", " "), "files": files}, indent=2))
