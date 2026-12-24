"""HUD данжа 20-го дня: textures/gui/hud/dungeon.png (256 × 64). Запуск из корня: python tools/gui_art/dungeon_hud.py"""
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / 'src/main/resources/assets/moon_dark/textures/gui/hud/dungeon.png'
im = Image.new('RGBA', (256, 64))
P = im.putpixel


def rect(x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            P((x, y), c)


# Табличка: тёмный камень, двойная кромка, срезанные углы, кристаллы по бокам
W, H = 170, 32
for y in range(H):
    for x in range(W):
        cut = min(x, W - 1 - x) + min(y, H - 1 - y)
        if cut < 3:
            continue
        edge = min(x, y, W - 1 - x, H - 1 - y, cut - 3)
        P((x, y), (10, 7, 15, 255) if edge == 0 else (92, 62, 140, 255) if edge == 1 and y < H // 2 else (58, 40, 88, 255) if edge == 1 else (20, 15, 28, 225))
rect(41, 5, 41, 26, (58, 40, 88, 255))
for x0 in (0, W - 1):
    for d, c in ((2, (92, 31, 160, 255)), (1, (154, 59, 242, 255)), (0, (240, 210, 255, 255))):
        for y in range(H // 2 - 1 - d * 2, H // 2 + 1 + d * 2):
            for x in range(x0 - (2 - d), x0 + (2 - d) + 1):
                if 0 <= x < W:
                    P((x, y), c)
rect(43, 19, 164, 25, (8, 5, 12, 255))
rect(44, 20, 163, 24, (30, 22, 42, 255))

# Полосы: обычная и тревожная
for y0, ramp in ((34, ((215, 170, 255), (154, 59, 242), (125, 40, 210), (100, 30, 175), (70, 20, 125))),
                 (40, ((255, 180, 170), (240, 60, 60), (205, 35, 45), (165, 25, 38), (115, 15, 28)))):
    for i, c in enumerate(ramp):
        rect(0, y0 + i, 119, y0 + i, c + (255,))

# Факел 11 × 18: горит и погас
LIT = """
.....a.....
....aa.....
....aba....
...abba....
...abcba...
..abccba...
..abcdcba..
..abcdcba..
...bcccb...
...obbbo...
...okkko...
....oko....
....oko....
....oko....
....oko....
....oko....
.....o.....
...........
""".strip('\n').split('\n')
COL = {'a': (90, 30, 160, 255), 'b': (154, 59, 242, 255), 'c': (207, 134, 255, 255), 'd': (250, 235, 255, 255), 'o': (12, 9, 17, 255), 'k': (74, 66, 92, 255)}
for y, row in enumerate(LIT):
    for x, ch in enumerate(row):
        if ch == '.':
            continue
        P((176 + x, y), COL[ch])
        if ch in 'ok':
            P((188 + x, y), COL[ch])
for x, y, c in ((5, 8, (60, 52, 72, 255)), (4, 9, (40, 34, 50, 255)), (5, 9, (60, 52, 72, 255)), (6, 9, (40, 34, 50, 255)), (6, 6, (60, 52, 72, 120)), (5, 4, (60, 52, 72, 70))):
    P((188 + x, y), c)
im.save(OUT)
