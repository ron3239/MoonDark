"""Передатчик Владений, вариант «Алтарь» (правки 8): текстуры, модели и состояния блоков.

Ядро — кристалл в тёмной оправе со стойками (референс «Правки/блоки/main.webp»), пилон — колонна
из двух блоков: ступенчатое основание и рунная колонна, сверху кристалл (референс «Снимок экрана
… 030617.png»). Основание ступени III — «Камень алтаря». Порт не трогаем: он утверждён.

Запуск из корня проекта: python tools/transmitter_blocks/gen.py
"""
import json
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "moon_dark")
TEX = os.path.join(ROOT, "textures", "block")
MODELS = os.path.join(ROOT, "models", "block")
ITEMS = os.path.join(ROOT, "models", "item")
STATES = os.path.join(ROOT, "blockstates")


def hexc(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


# Палитры сняты с референсов
DARK = [hexc(c) for c in ("0d0a11", "16111b", "1c1520", "201926", "2a2131", "33293b")]
STONE = [hexc(c) for c in ("1e1b22", "24202a", "2b2731", "322e38", "3b3640", "45404a")]
MORTAR = hexc("120f16")
CRYSTAL = [hexc(c) for c in ("4a2380", "5d2d96", "7742aa", "8246b7", "9247f0", "b65fde", "d59cf5", "f0d8ff")]
RUNE = [hexc(c) for c in ("7a2fd0", "a94ef0", "d55efe", "f2c4ff")]


def new():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def save(img, name):
    img.save(os.path.join(TEX, name + ".png"))


def noise_fill(img, pal, rnd, weights=None):
    for y in range(16):
        for x in range(16):
            img.putpixel((x, y), rnd.choices(pal, weights=weights)[0])


def frame_tex():
    """Оправа ядра: тёмный обсидиан, крупные плиты, светлая фаска по краю."""
    rnd = random.Random(11)
    img = new()
    noise_fill(img, DARK[1:5], rnd, [3, 4, 3, 1])
    for i in range(16):
        img.putpixel((i, 0), DARK[5])
        img.putpixel((0, i), DARK[5])
        img.putpixel((i, 15), DARK[0])
        img.putpixel((15, i), DARK[0])
    # шов между плитами
    for x in range(1, 15):
        img.putpixel((x, 8), DARK[0])
    for y in range(1, 8):
        img.putpixel((6, y), DARK[0])
    for y in range(9, 15):
        img.putpixel((11, y), DARK[0])
    # редкие фиолетовые искры в камне
    for _ in range(3):
        img.putpixel((rnd.randint(2, 13), rnd.randint(2, 13)), CRYSTAL[1])
    save(img, "void_transmitter_frame")


def crystal_tex(name, seed):
    """Кристалл: крупные грани разной яркости и блики по диагонали, как на референсе."""
    rnd = random.Random(seed)
    img = new()
    # грани — пятна 3–5 px одного тона
    tones = [rnd.choice(CRYSTAL[1:6]) for _ in range(12)]
    centers = [(rnd.randint(0, 15), rnd.randint(0, 15)) for _ in range(12)]
    for y in range(16):
        for x in range(16):
            k = min(range(12), key=lambda i: (centers[i][0] - x) ** 2 + (centers[i][1] - y) ** 2)
            c = tones[k]
            if rnd.random() < 0.18:
                c = CRYSTAL[max(0, CRYSTAL.index(c) - 1)]
            img.putpixel((x, y), c)
    # диагональные блики
    for d in range(-2, 3):
        for x in range(16):
            y = x + d * 6 - 2
            if 0 <= y < 16 and rnd.random() < 0.55:
                img.putpixel((x, y), CRYSTAL[6] if d != 0 else CRYSTAL[7])
    for _ in range(4):
        img.putpixel((rnd.randint(1, 14), rnd.randint(1, 14)), CRYSTAL[7])
    save(img, name)


def brick_tex():
    """Камень основания пилона: тёмный кирпич, ряды по 4 px со смещением."""
    rnd = random.Random(21)
    img = new()
    noise_fill(img, STONE[1:5], rnd, [2, 4, 4, 2])
    for y in (3, 7, 11, 15):
        for x in range(16):
            img.putpixel((x, y), MORTAR)
    for row, y0 in enumerate((0, 4, 8, 12)):
        off = 0 if row % 2 == 0 else 4
        for x in range(off, 16 + off, 8):
            for y in range(y0, y0 + 3):
                img.putpixel((x % 16, y), MORTAR)
        # верхняя кромка кирпича светлее
        for x in range(16):
            if img.getpixel((x, y0)) != MORTAR:
                img.putpixel((x, y0), STONE[5] if rnd.random() < 0.5 else STONE[4])
    save(img, "void_pylon_brick")


def cap_tex():
    """Капитель и плинт: гладкая тёмная плита с рамкой."""
    rnd = random.Random(31)
    img = new()
    noise_fill(img, DARK[2:5], rnd, [3, 4, 2])
    for i in range(16):
        for p in ((i, 0), (0, i)):
            img.putpixel(p, DARK[5])
        for p in ((i, 15), (15, i)):
            img.putpixel(p, DARK[0])
    for i in range(3, 13):
        img.putpixel((i, 3), DARK[1])
        img.putpixel((3, i), DARK[1])
        img.putpixel((i, 12), DARK[5])
        img.putpixel((12, i), DARK[5])
    save(img, "void_pylon_cap")


RUNE_GLYPHS = [
    ["x.x", ".x.", "x.x"],
    ["xx.", ".x.", ".xx"],
    [".x.", "xxx", ".x."],
    ["x..", "xxx", "..x"],
    ["xxx", "x.x", ".x."],
]


def rune_textures():
    """Колонна пилона: тёмная основа (void_pylon_rune) и светящийся слой рун (void_pylon_rune_glow).

    Колонна шириной 8 px (4..12 по модели), поэтому рисунок — в столбцах 4..11; рамка панели светится.
    """
    rnd = random.Random(41)
    base = new()
    noise_fill(base, DARK[1:5], rnd, [2, 4, 3, 1])
    glow = new()
    # торцевые столбики колонны — светлее, как каменная обвязка
    for y in range(16):
        for x in (4, 11):
            base.putpixel((x, y), DARK[5])
    # светящиеся вертикальные линии вдоль обвязки
    for y in range(16):
        for x in (5, 10):
            glow.putpixel((x, y), RUNE[1] if y % 5 else RUNE[2])
    # руны в центре колонны
    y = 1
    i = 0
    while y + 3 <= 16:
        g = RUNE_GLYPHS[i % len(RUNE_GLYPHS)]
        for dy, row in enumerate(g):
            for dx, ch in enumerate(row):
                if ch == "x":
                    glow.putpixel((6 + dx, y + dy), RUNE[2] if rnd.random() < 0.7 else RUNE[3])
        y += 4
        i += 1
    # под светом — подложка темнее, чтобы руны читались
    for y in range(16):
        for x in range(5, 11):
            if glow.getpixel((x, y))[3] == 0:
                base.putpixel((x, y), DARK[0] if rnd.random() < 0.6 else DARK[1])
    save(base, "void_pylon_rune")
    save(glow, "void_pylon_rune_glow")


def altar_stone_textures():
    """Камень алтаря: сверху — плита с инкрустированной фиолетовой жилой по кругу, сбоку — кирпич."""
    rnd = random.Random(51)
    top = new()
    noise_fill(top, DARK[1:5], rnd, [2, 4, 3, 1])
    for i in range(16):
        top.putpixel((i, 0), DARK[5])
        top.putpixel((0, i), DARK[5])
        top.putpixel((i, 15), DARK[0])
        top.putpixel((15, i), DARK[0])
    # жила: ромб через середины сторон — плиты 3×3 складываются в узор
    for i in range(8):
        for (x, y) in ((7 - i, i), (8 + i, i), (7 - i, 15 - i), (8 + i, 15 - i)):
            top.putpixel((x, y), CRYSTAL[4] if i % 3 else CRYSTAL[5])
    top.putpixel((7, 7), CRYSTAL[6])
    top.putpixel((8, 8), CRYSTAL[6])
    save(top, "void_altar_stone_top")
    side = new()
    noise_fill(side, DARK[1:5], rnd, [2, 4, 3, 1])
    for x in range(16):
        side.putpixel((x, 0), DARK[5])
        side.putpixel((x, 15), DARK[0])
        side.putpixel((x, 7), DARK[0])
    for (x0, y0, y1) in ((5, 1, 7), (12, 8, 15)):
        for y in range(y0, y1):
            side.putpixel((x0, y), DARK[0])
    for x in range(2, 14, 3):
        side.putpixel((x, 4), CRYSTAL[2])
    save(side, "void_altar_stone_side")


# ===== Модели =====

LIGHT = {"block_light": 15, "sky_light": 15}


def box(fr, to, tex, faces="nsewud", light=False, cull=None):
    names = {"n": "north", "s": "south", "e": "east", "w": "west", "u": "up", "d": "down"}
    el = {"from": fr, "to": to, "faces": {names[f]: {"texture": tex} for f in faces}}
    if cull:
        for f, c in cull.items():
            el["faces"][names[f]]["cullface"] = c
    if light:
        el["neoforge_data"] = LIGHT
        el["shade"] = False
    return el


def overlay(fr, to, tex):
    """Светящийся слой по боковым граням чуть шире основы — руны поверх колонны."""
    e = 0.01
    return box([fr[0] - e, fr[1], fr[2] - e], [to[0] + e, to[1], to[2] + e], tex, "nsew", light=True)


def model(name, textures, elements, cutout=False, parent="minecraft:block/block"):
    m = {"parent": parent, "textures": textures, "elements": elements}
    if cutout:
        m["render_type"] = "minecraft:cutout"
    with open(os.path.join(MODELS, name + ".json"), "w", encoding="utf-8") as f:
        json.dump(m, f, indent=2)


def transmitter_model():
    els = [box([0, 0, 0], [16, 2, 16], "#frame", cull={"d": "down"})]
    for x, z in ((1, 1), (13, 1), (1, 13), (13, 13)):
        els.append(box([x, 2, z], [x + 2, 11, z + 2], "#frame"))
        els.append(box([x - 0.5, 11, z - 0.5], [x + 2.5, 12, z + 2.5], "#frame"))
    els.append(box([3.5, 2, 3.5], [12.5, 14, 12.5], "#crystal", light=True))
    model("void_transmitter", {"particle": "moon_dark:block/void_transmitter_crystal",
                               "frame": "moon_dark:block/void_transmitter_frame",
                               "crystal": "moon_dark:block/void_transmitter_crystal"}, els)


PYLON_TEX = {"particle": "moon_dark:block/void_pylon_brick", "brick": "moon_dark:block/void_pylon_brick",
             "cap": "moon_dark:block/void_pylon_cap", "rune": "moon_dark:block/void_pylon_rune",
             "glow": "moon_dark:block/void_pylon_rune_glow", "crystal": "moon_dark:block/void_pylon_crystal"}


def crystal_top(y0):
    """Кристалл-навершие: три уступа к острию."""
    return [box([5, y0, 5], [11, y0 + 2, 11], "#crystal", light=True),
            box([6, y0 + 2, 6], [10, y0 + 3, 10], "#crystal", light=True),
            box([7, y0 + 3, 7], [9, y0 + 4, 9], "#crystal", light=True)]


def pylon_models():
    bottom = [box([0, 0, 0], [16, 3, 16], "#brick", cull={"d": "down"}),
              box([2, 3, 2], [14, 6, 14], "#brick"),
              box([3, 6, 3], [13, 8, 13], "#cap"),
              box([4, 8, 4], [12, 16, 12], "#rune", "nsew"),
              overlay([4, 8, 4], [12, 16, 12], "#glow")]
    middle = [box([4, 0, 4], [12, 16, 12], "#rune", "nsew"), overlay([4, 0, 4], [12, 16, 12], "#glow")]
    top = [box([4, 0, 4], [12, 9, 12], "#rune", "nsew"), overlay([4, 0, 4], [12, 9, 12], "#glow"),
           box([3, 9, 3], [13, 11, 13], "#cap"), box([4, 11, 4], [12, 12, 12], "#cap")] + crystal_top(12)
    single = [box([1, 0, 1], [15, 2, 15], "#brick", cull={"d": "down"}),
              box([3, 2, 3], [13, 4, 13], "#cap"),
              box([4, 4, 4], [12, 10, 12], "#rune", "nsew"), overlay([4, 4, 4], [12, 10, 12], "#glow"),
              box([3, 10, 3], [13, 12, 13], "#cap")] + crystal_top(12)
    for name, els in (("bottom", bottom), ("middle", middle), ("top", top), ("single", single)):
        model("void_pylon_" + name, PYLON_TEX, els, cutout=True)
    with open(os.path.join(STATES, "void_pylon.json"), "w", encoding="utf-8") as f:
        json.dump({"variants": {"part=" + p: {"model": "moon_dark:block/void_pylon_" + p}
                                for p in ("bottom", "middle", "top", "single")}}, f, indent=2)


def altar_stone_model():
    with open(os.path.join(MODELS, "void_altar_stone.json"), "w", encoding="utf-8") as f:
        json.dump({"parent": "minecraft:block/cube_bottom_top",
                   "textures": {"top": "moon_dark:block/void_altar_stone_top",
                                "bottom": "moon_dark:block/void_altar_stone_side",
                                "side": "moon_dark:block/void_altar_stone_side"}}, f, indent=2)
    with open(os.path.join(STATES, "void_altar_stone.json"), "w", encoding="utf-8") as f:
        json.dump({"variants": {"": {"model": "moon_dark:block/void_altar_stone"}}}, f, indent=2)


def item_models():
    for item, parent in (("void_transmitter", "void_transmitter"), ("void_pylon", "void_pylon_single"),
                         ("void_altar_stone", "void_altar_stone")):
        with open(os.path.join(ITEMS, item + ".json"), "w", encoding="utf-8") as f:
            json.dump({"parent": "moon_dark:block/" + parent}, f, indent=2)


def main():
    frame_tex()
    crystal_tex("void_transmitter_crystal", 7)
    crystal_tex("void_pylon_crystal", 9)
    brick_tex()
    cap_tex()
    rune_textures()
    altar_stone_textures()
    transmitter_model()
    pylon_models()
    altar_stone_model()
    item_models()
    print("ok")


if __name__ == "__main__":
    main()
