"""Zamienia tła instalatora na BMP dla każdego powiększenia ekranu w Windows. Użycie: python scale.py <folder wyjściowy>"""
import pathlib, sys
from PIL import Image

here, out = pathlib.Path(__file__).parent, pathlib.Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
# Wycinki w jednostkach projektu 760 x 440, te same co w FreeWave.iss.
parts = {"start": ("start", None), "busy": ("busy", None), "done": ("done", None),
         "tick-on": ("start", (44, 322, 200, 24)), "tick-off": ("start-off", (44, 322, 200, 24)), "bar": ("busy-full", (44, 262, 320, 8))}
for percent in range(100, 201, 25):
    k = percent / 100
    for name, (source, box) in parts.items():
        image = Image.open(here / f"{source}.png").convert("RGB").resize((round(760 * k), round(440 * k)), Image.LANCZOS)
        if box:
            x, y, w, h = (int(v * k) for v in box)
            image = image.crop((x, y, x + w, y + h))
        image.save(out / f"{name}-{percent}.bmp")
