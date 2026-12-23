"""Текстура Ядра ауры (16×16): гранёное сердце-кристалл в тёмной оправе. Запуск: python aura_core.py <src/main/resources>."""
import os
import sys
from PIL import Image

ART = [
    "................",
    ".......##.......",
    "......#ww#......",
    ".o...#lwwv#...o.",
    ".oo.#llwvvv#.oo.",
    ".o#o#llwvvd#o#o.",
    "..#ollhhhvvdo#..",
    "...#lhWWhvvd#...",
    "...#lhWWhvdd#...",
    "..#ovlhhvvddo#..",
    ".o#o#vvvvdd#o#o.",
    ".oo.#vvvddd#.oo.",
    ".o...#vddd#...o.",
    "......#dd#......",
    ".......##.......",
    "................",
]
LUT = {"#": (18, 8, 30), "o": (92, 74, 120), "w": (244, 232, 255), "l": (206, 166, 255), "v": (140, 70, 240), "d": (78, 26, 160),
       "h": (232, 200, 255), "W": (255, 255, 255)}
img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
for y, row in enumerate(ART):
    for x, ch in enumerate(row):
        if ch in LUT:
            img.putpixel((x, y), LUT[ch] + (255,))
img.save(os.path.join(sys.argv[1], "assets/moon_dark/textures/item/aura_core.png"))
