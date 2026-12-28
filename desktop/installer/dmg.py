"""Okno DMG na Maca: dmgbuild -s desktop/installer/dmg.py -D app=<FreeWave.app> FreeWave <plik.dmg>"""
import os
from PIL import Image

app = defines["app"]
here = "desktop/installer"
os.makedirs("build", exist_ok=True)
# Finder bierze ostrzejszy obraz z pliku @2x.
picture = Image.open(f"{here}/dmg.png").convert("RGB")
picture.save("build/dmg@2x.png")
picture.resize((660, 420), Image.LANCZOS).save("build/dmg.png")

files = [app]
symlinks = {"Programy": "/Applications"}
icon = "desktop/icon.icns"
background = "build/dmg.png"
window_rect = ((200, 160), (660, 448))
icon_size = 112
text_size = 13
icon_locations = {"FreeWave.app": (170, 240), "Programy": (490, 240)}
show_status_bar = show_tab_view = show_toolbar = show_pathbar = show_sidebar = False
default_view = "icon-view"
format = "UDZO"
