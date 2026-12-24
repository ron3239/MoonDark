"""
Картинки HUD Монарха и полос боссов. Рисуются один раз кодом, игра использует готовые файлы.

    python tools/gui_art/gen.py          → textures/gui/hud/{monarch,boss_bars}.png

Раскладка читается в client/MonarchHudOverlay и client/BossBars — меняя её, менять и там.
"""
import math
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/moon_dark/textures/gui/hud"


def c(h, a=255):
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(4))


def ramp(colors, t):
    t = max(0, min(1, t)) * (len(colors) - 1)
    i = min(int(t), len(colors) - 2)
    return mix(colors[i], colors[i + 1], t - i)


class Art:
    def __init__(self, w, h):
        self.im = Image.new("RGBA", (w, h))
        self.p = self.im.load()

    def px(self, x, y, col):
        if 0 <= x < self.im.width and 0 <= y < self.im.height:
            self.p[x, y] = col if len(col) == 4 else (*col, 255)

    def rect(self, x, y, w, h, col):
        for i in range(w):
            for j in range(h):
                self.px(x + i, y + j, col)

    def ascii(self, x, y, rows, pal):
        for j, r in enumerate(rows):
            for i, ch in enumerate(r):
                if ch in pal:
                    self.px(x + i, y + j, pal[ch])

    def disc(self, cx, cy, r, f):
        """f(расстояние 0..1, угол) → цвет или None."""
        for y in range(int(cy - r) - 1, int(cy + r) + 2):
            for x in range(int(cx - r) - 1, int(cx + r) + 2):
                d = math.hypot(x + .5 - cx, y + .5 - cy)
                if d <= r:
                    col = f(d / r, math.atan2(y + .5 - cy, x + .5 - cx))
                    if col:
                        self.px(x, y, col)


# ===================== HUD Монарха =====================
# Амулет: чёрный обод с серебряной кромкой, фиолетовый камень; тёмный предмет лежит на светлой подложке
AMULET = [
    ".....s....s.....",
    "....s......s....",
    "...s........s...",
    "...s........s...",
    "....ss.oo.ss....",
    "......okko......",
    "....ookSSkoo....",
    "...okkSvvSkko...",
    "...okSvLLvSko...",
    "..okkSvLWvSkko..",
    "..okkSVvvVSkko..",
    "...okkSVVSkko...",
    "...okkkSSkkko...",
    "....ookkkkoo....",
    "......oooo......",
    "................",
]
AMULET_PAL = {"s": c("d8d2e6"), "o": c("08060c"), "k": c("2a2140"), "S": c("cfc6e4"), "v": c("a24bff"), "V": c("6a22c8"),
              "L": c("d9a8ff"), "W": c("ffffff")}
# Воин на поле: тёмная фигура с мечом и горящими глазами
WARRIOR = [
    "....ooo.....o",
    "...okkko...ol",
    "...oekeo..olo",
    "...okkko.olo.",
    "..oolkloolo..",
    ".okklklkoo...",
    ".okokkkokvo..",
    ".oko.kko.o...",
    "..o.okkko....",
    "...okokko....",
    "...oko.oko...",
    "...oo..ooo...",
]
WARRIOR_PAL = {"o": c("0a0710"), "k": c("3c2c5c"), "l": c("b79cff"), "e": c("f0b8ff"), "v": c("8a3cff")}


def monarch():
    a = Art(256, 64)
    rim = [c("f0ecff"), c("a99bc8"), c("5a4a80"), c("2a2040")]
    for i, (hi, lo) in enumerate(((c("e9dcff"), c("7a5cc0")), (c("77708c"), c("3a3548")), (c("2c2638"), c("17131f")))):
        x = 14 + i * 28

        def f(d, ang, hi=hi, lo=lo, i=i):
            up = (1 - math.sin(ang + math.pi / 4)) / 2  # свет слева сверху
            if d > .93:
                return c("0a0710")
            if d > .76:
                return ramp(rim, 1 - up if i != 2 else .5 + (1 - up) / 2)
            if d > .69:
                return c("0a0710")
            return mix(hi, lo, d * .9)
        a.disc(x, 14, 14, f)
        if i == 0:  # готов: фиолетовые искры на ободе
            for k in range(8):
                g = k * math.pi / 4 + math.pi / 8
                a.px(int(x + math.cos(g) * 11.6), int(14 + math.sin(g) * 11.6), c("c58aff"))
    a.ascii(84, 0, AMULET, AMULET_PAL)
    grey = {k: mix(v, (90, 86, 104, 255), .72) for k, v in AMULET_PAL.items()}
    grey["o"] = c("08060c")
    a.ascii(100, 0, AMULET, grey)
    a.ascii(116, 0, WARRIOR, WARRIOR_PAL)

    # Рамка полосы ауры 104 × 16, окно 96 × 8 с точки (4; 4)
    ox, oy, w, h = 0, 28, 104, 16
    a.rect(ox + 2, oy + 1, w - 4, h - 2, c("0a0710"))
    a.rect(ox + 1, oy + 2, w - 2, h - 4, c("0a0710"))
    for x in range(2, w - 2):
        a.px(ox + x, oy + 2, mix(c("b8a6dc"), c("5a4a80"), abs(x - w / 2) / (w / 2)))
        a.px(ox + x, oy + h - 3, c("3b2a63"))
    for y in range(3, h - 3):
        a.px(ox + 2, oy + y, c("8a78b4"))
        a.px(ox + w - 3, oy + y, c("3b2a63"))
    a.rect(ox + 3, oy + 3, w - 6, h - 6, c("0a0710"))
    a.rect(ox + 4, oy + 4, w - 8, h - 8, c("1c1530"))
    for y in range(8):  # пустое окно: еле видные прожилки
        for x in range(96):
            if (x * 7 + y * 13) % 29 == 0:
                a.px(ox + 4 + x, oy + 4 + y, c("2a2046"))
    for sx in (0, 1):  # зубцы по углам — полумесяцы Малхора
        for k, (dx, dy) in enumerate(((0, 5), (0, 6), (0, 7), (0, 8), (0, 9), (0, 10), (1, 4), (1, 11))):
            a.px(ox + (w - 1 - dx if sx else dx), oy + dy, c("d8ccf4") if k in (2, 3) else c("6a4bb0"))

    # Заливка: кристаллы ауры и погасшая (перезарядка)
    rnd = random.Random(4)
    for row, cols in ((44, [c("e2bcff"), c("b56cff"), c("8a3cff"), c("5a1fc0")]), (52, [c("8a8496"), c("6a6478"), c("504a5e"), c("383346")])):
        for x in range(96):
            facet = ((x // 6) * 37 % 5 - 2) * .05
            for y in range(8):
                t = y / 7 + facet + (.10 if (x + y) % 6 == 0 else 0)
                a.px(x, row + y, ramp(cols, t))
        for _ in range(14):
            x, y = rnd.randrange(96), rnd.randrange(1, 5)
            a.px(x, row + y, mix(cols[0], (255, 255, 255, 255), .6 if row == 44 else .1))
    a.im.save(OUT / "monarch.png")


# ===================== Полосы боссов =====================
# Каждая — 48 точек по высоте: рамка 216 × 32 сверху, заливка 184 × 8 с точки (0; 32), отметка фазы 7 × 7 — (188; 32) и (196; 32).
BAR_W, BAR_H, WIN_X, WIN_Y, WIN_W, WIN_H = 216, 32, 16, 14, 184, 8


def frame(a, oy, edge, body, dark):
    """Общая основа: пластина с фаской и окно под заливку."""
    for y in range(9, 27):
        inset = abs(y - 17.5) - 5
        x0 = 6 + max(0, int(inset))
        for x in range(x0, BAR_W - x0):
            a.px(x, oy + y, body((x, y)))
        a.px(x0 - 1, oy + y, dark)
        a.px(BAR_W - x0, oy + y, dark)
    for x in range(9, BAR_W - 9):
        a.px(x, oy + 9, dark)
        a.px(x, oy + 26, dark)
    for x in range(10, BAR_W - 10):
        a.px(x, oy + 10, edge[0])
        a.px(x, oy + 25, edge[2])
    for x in range(WIN_X - 2, WIN_X + WIN_W + 2):
        for y in (WIN_Y - 2, WIN_Y + WIN_H + 1):
            a.px(x, oy + y, edge[1] if y < 16 else edge[2])
    for y in range(WIN_Y - 2, WIN_Y + WIN_H + 2):
        a.px(WIN_X - 2, oy + y, edge[1])
        a.px(WIN_X + WIN_W + 1, oy + y, edge[2])
    a.rect(WIN_X - 1, oy + WIN_Y - 1, WIN_W + 2, WIN_H + 2, dark)


def fill(a, oy, cols, texture):
    for x in range(WIN_W):
        for y in range(WIN_H):
            a.px(x, oy + 32 + y, texture(x, y, ramp(cols, y / (WIN_H - 1)), cols))


def pip(a, oy, lit, dim):
    d = ["...o...", "..oho..", ".ohmmo.", "ohmmmlo", ".ommlo.", "..olo..", "...o..."]
    for k, (h, m, l, o) in enumerate((lit, dim)):
        a.ascii(188 + 8 * k, oy + 32, d, {"o": o, "h": h, "m": m, "l": l})


def sun(a, cx, cy, r, gold, core):
    """Солнце Цитадели."""
    a.disc(cx, cy, r + 1.2, lambda d, g: c("2a1c08"))
    for k in range(8):
        g = k * math.pi / 4
        for q in range(int(r) + 1, int(r) + 4):
            x, y = cx + math.cos(g) * q, cy + math.sin(g) * q
            a.px(int(x), int(y), gold[1] if q < r + 3 else gold[2])
    a.disc(cx, cy, r, lambda d, g: gold[0] if g < -.6 and d > .5 else gold[1] if d > .5 else core[0] if d < .3 else core[1])


def castellan(a, oy, shield):
    gold = [c("ffe39a"), c("d8a840"), c("8a5c1c")]
    rnd = random.Random(2 + shield)
    veins = {(rnd.randrange(8, 208) + k, 10 + (k * s + b) % 16) for _ in range(16) for s in (1, 2) for b in (rnd.randrange(16),) for k in range(3)}
    frame(a, oy, gold, lambda p: c("a9a9b4") if p in veins else c("e6e4e0") if p[1] < 13 else c("cfcdca"), c("1c1408"))
    for sx in (0, 1):  # башенки по краям
        x = 2 if not sx else BAR_W - 14
        a.rect(x, oy + 7, 12, 22, c("1c1408"))
        a.rect(x + 1, oy + 8, 10, 20, c("dcdad6"))
        a.rect(x + 1, oy + 8, 10, 2, gold[1])
        a.rect(x + 1, oy + 26, 10, 2, gold[2])
        for t in (0, 4, 8):
            a.rect(x + t, oy + 3, 4 if t < 8 else 4, 5, c("1c1408"))
            a.rect(x + t + 1, oy + 4, 2, 4, gold[0])
        a.rect(x + 4, oy + 13, 4, 9, c("1c1408"))
        a.rect(x + 5, oy + 14, 2, 7, c("5ce0ff"))
        a.px(x + 5, oy + 14, c("ffffff"))
    cx = BAR_W / 2
    if shield:  # Страж: щит Эгиды
        rows = ["ooooooooooooooo", "oggggggggggggGo", "ogwwwwwbwwwwwGo", "ogwwwwbBbwwwwGo", "ogwwwbBWBbwwwGo", "ogwwwwbBbwwwwGo", ".ogwwwwbwwwwGo.",
                "..ogwwwbwwwGo..", "...ogwwbwwGo...", "....oggbgGo....", "......ooo......"]
        a.ascii(int(cx) - 7, oy + 0, rows, {"o": c("1c1408"), "g": gold[0], "G": gold[2], "w": c("e6e4e0"), "b": c("5ce0ff"), "B": c("b8f4ff"), "W": c("ffffff")})
    else:  # Командор: солнце на знамени
        a.rect(int(cx) - 13, oy + 3, 26, 9, c("1c1408"))
        a.rect(int(cx) - 12, oy + 4, 24, 7, c("8a2020"))
        a.rect(int(cx) - 12, oy + 4, 24, 1, gold[0])
        sun(a, cx, oy + 6.5, 4.2, gold, (c("ffffff"), c("ffe39a")))

    def tex(x, y, col, cols):
        if x % 23 == 0:
            return mix(col, c("0a3850"), .55)
        if y == 4 and x % 23 > 4:
            return mix(col, (255, 255, 255, 255), .45)
        return col
    fill(a, oy, [c("d8fbff"), c("6ae4ff"), c("2aa8dc"), c("146088")] if not shield else [c("fff6cc"), c("ffd35c"), c("d89a24"), c("8a5410")], tex)
    pip(a, oy, (c("ffffff"), c("6ae4ff"), c("1c7ca8"), c("1c1408")), (c("8a8a90"), c("5c5c64"), c("3a3a40"), c("1c1408")))


def askadar(a, oy):
    gold = [c("ffe9a0"), c("e0a83c"), c("80501a")]
    rnd = random.Random(9)
    stars = {(rnd.randrange(8, 208), rnd.choice((11, 12, 23, 24))): rnd.random() for _ in range(46)}

    def body(p):
        if p in stars:
            return mix(c("5a78d8"), c("ffffff"), stars[p])
        x, y = p  # чешуя: дуги со сдвигом рядов
        r = (x + (y // 4 % 2) * 4) % 8
        return c("101a44") if (y % 4 == 3 and r in (3, 4)) or (y % 4 == 2 and r in (1, 2, 5, 6)) else c("1e2e68") if y % 4 == 0 else c("182456")
    frame(a, oy, gold, body, c("060a1c"))
    for sx in (0, 1):  # кристаллы Звёздной руды
        for i, (x, h) in enumerate(((3, 8), (6, 13), (10, 10))):
            for y in range(h):
                w = 1 if y < 2 else 2 if y > h - 2 else 3
                for q in range(w):
                    X = x + q - w // 2
                    col = c("ffffff") if q == 0 and y < h / 2 else c("a8d8ff") if q < 2 else c("5a90dc")
                    a.px(BAR_W - 1 - X if sx else X, oy + 18 - h // 2 + y, col)
    cx = int(BAR_W / 2)
    wing = ["o..........", "oo.........", "ogo.oo.....", "obgoogo....", "obbgbbgoo..", "obsbgbbbgo.", ".obbbbsbbgo", "..oobbbbbbo", "....ooobbbo", ".......oooo"]
    pal = {"o": c("060a1c"), "g": gold[1], "b": c("2a3c8c"), "s": c("ffffff")}
    a.ascii(cx - 16, oy + 1, wing, pal)
    a.ascii(cx + 5, oy + 1, [r[::-1] for r in wing], pal)
    a.disc(cx, oy + 6.5, 6, lambda d, g: c("060a1c"))
    star = ["....w....", "....w....", "...wyw...", "..wyyyw..", "wwyyWyyww", "..wyyyw..", "...wyw...", "....w....", "....w...."]
    a.ascii(cx - 4, oy + 2, star, {"w": gold[0], "y": c("ffd76a"), "W": c("ffffff")})

    def tex(x, y, col, cols):
        k = (x * 31 + y * 57) % 97
        return c("ffffff") if k == 0 else mix(col, cols[0], .5) if k < 5 else mix(col, c("20104a"), .25) if (x + y * 2) % 17 < 2 else col
    fill(a, oy, [c("fff4c0"), c("ffc64a"), c("f08a2a"), c("8a3a4a")], tex)
    pip(a, oy, (c("ffffff"), c("ffd76a"), c("c9962b"), c("060a1c")), (c("6a78a8"), c("3a4674"), c("222c54"), c("060a1c")))


def malkhor(a, oy):
    edge = [c("8a78b4"), c("5a4a80"), c("241a3c")]
    rnd = random.Random(5)
    cracks = set()
    for _ in range(18):
        x, y = rnd.randrange(8, 208), rnd.choice((10, 24))
        for _ in range(rnd.randrange(4, 9)):
            cracks.add((x, y))
            x += rnd.choice((-1, 1))
            y += rnd.choice((0, 0, 1 if y < 16 else -1))
    frame(a, oy, edge, lambda p: c("b05cff") if p in cracks else c("191426") if (p[0] // 9 + p[1] // 9) % 2 else c("0f0c18"), c("050308"))
    for sx in (0, 1):  # осколки, оторванные от края
        for x, y, w, h in ((0, 13, 3, 6), (4, 8, 4, 5), (4, 22, 4, 5), (9, 3, 4, 4), (9, 28, 3, 3)):
            X = BAR_W - x - w if sx else x
            a.rect(X, oy + y, w, h, c("050308"))
            if w > 2:
                a.rect(X + 1, oy + y + 1, w - 2, h - 2, c("3b2a63"))
                a.px(X + (w - 2 if sx else 1), oy + y + 1, c("b79cff"))
    cx = int(BAR_W / 2)
    crown = ["o.....o.....o", "vo...ovo...ov", "kvo.ovkvo.ovk", "kkvovkkkvovkk", "okkvkkwkkvkko", "okkkkwWwkkkko", "okkkkkwkkkkko", "ovvvvvvvvvvvo", ".ooooooooooo."]
    a.ascii(cx - 6, oy + 2, crown, {"o": c("050308"), "k": c("241a3c"), "v": c("a24bff"), "w": c("d9a8ff"), "W": c("ffffff")})
    jag = [rnd.randrange(0, 3) for _ in range(WIN_W)]

    def tex(x, y, col, cols):
        if (x + jag[x] + y) % 19 == 0:
            return c("14081f")
        return mix(col, (255, 255, 255, 255), .5) if (x * 13 + y * 29) % 83 == 0 else col
    fill(a, oy, [c("e6b8ff"), c("a24bff"), c("6a22c8"), c("2c0c60")], tex)
    pip(a, oy, (c("ffffff"), c("c070ff"), c("6a22c8"), c("050308")), (c("5a5068"), c("3a3246"), c("221c2c"), c("050308")))


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    monarch()
    a = Art(256, 256)
    castellan(a, 0, 0)
    castellan(a, 48, 1)
    askadar(a, 96)
    malkhor(a, 144)
    a.im.save(OUT / "boss_bars.png")


if __name__ == "__main__":
    main()
