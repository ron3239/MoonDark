"""Строительные блоки тем MoonDark (правки 4): текстуры, модели, состояния, добыча, рецепты, теги и названия.

Ориентир — Камень алтаря Передатчика: тёмная зернистая плита, светлая фаска сверху-слева, тёмный шов
снизу-справа и светящаяся жила. Набор один на все темы, меняется палитра (геймкарта, раздел 17):
Пустота (Монарх), Цитадель (Тинкер), Аскадар (Драконовод), Галерея (Живописец), Сделка (Договорщик).
Светящийся слой рисуется отдельной текстурой поверх основы и не темнеет ночью.

Запуск из корня проекта: python tools/theme_blocks/gen.py
"""
import json
import os
import random

from PIL import Image

RES = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources")
A = os.path.join(RES, "assets", "moon_dark")
D = os.path.join(RES, "data", "moon_dark")
MC = os.path.join(RES, "data", "minecraft", "tags")


def ramp(*cs):
    return [tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for c in cs]


# stone: от тёмного к светлому (6), mortar — шов, trim — обвязка (3), glow — свечение (4, последний почти белый)
THEMES = {
    "void": dict(ru="Пустоты", en="Void", stone=ramp("0d0a11", "16111b", "1c1520", "201926", "2a2131", "3b3046"), mortar=ramp("08060b")[0],
                 trim=ramp("2b2036", "46345a", "6a4f86"), glow=ramp("5d2d96", "9247f0", "b65fde", "f0d8ff"), seed=1,
                 dye="minecraft:purple_dye"),
    "citadel": dict(ru="Цитадели", en="Citadel", stone=ramp("a8a298", "c9c4ba", "d6d2c9", "dfdbd3", "e9e6df", "f8f6f1"), mortar=ramp("8d877c")[0],
                    trim=ramp("8a6420", "c79433", "f0cf72"), glow=ramp("1f5fb8", "2f8fe8", "5ad8f0", "e2fbff"), seed=2,
                    dye="minecraft:white_dye"),
    "star": dict(ru="Аскадара", en="Askadar", stone=ramp("0a1024", "101935", "152143", "1a294f", "22355f", "355080"), mortar=ramp("060a18")[0],
                 trim=ramp("7c5a1c", "c2902f", "f2d27c"), glow=ramp("3f6fd0", "7fb4ff", "ffe9a6", "ffffff"), seed=3,
                 dye="minecraft:blue_dye"),
    "gallery": dict(ru="Галереи", en="Gallery", stone=ramp("22140c", "2f1d12", "382417", "422b1c", "4f3524", "6b4a33"), mortar=ramp("160c06")[0],
                    trim=ramp("7e5a1e", "bd8c34", "ecc870"), glow=ramp("d8433c", "3fb85a", "3f7be0", "fff3d6"), seed=4,
                    dye="minecraft:brown_dye"),
    "pact": dict(ru="Сделки", en="Pact", stone=ramp("0b1613", "11211c", "162a24", "1b332c", "244138", "38604f"), mortar=ramp("060d0b")[0],
                 trim=ramp("5f431c", "9a7033", "d0a45c"), glow=ramp("14804e", "2fd07a", "8af0a8", "effff0"), seed=5,
                 dye="minecraft:green_dye"),
}


def new():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def grain(img, p, rnd, w=(3, 4, 3, 1), box=(0, 0, 16, 16)):
    for y in range(box[1], box[3]):
        for x in range(box[0], box[2]):
            img.putpixel((x, y), rnd.choices(p["stone"][1:5], weights=w)[0])


def bevel(img, p, x0, y0, x1, y1):
    """Плита: светлая кромка сверху и слева, тёмная снизу и справа."""
    for x in range(x0, x1):
        img.putpixel((x, y0), p["stone"][5])
        img.putpixel((x, y1 - 1), p["stone"][0])
    for y in range(y0, y1):
        img.putpixel((x0, y), p["stone"][5])
        img.putpixel((x1 - 1, y), p["stone"][0])
    img.putpixel((x1 - 1, y0), p["stone"][3])
    img.putpixel((x0, y1 - 1), p["stone"][3])


def g(p, i, k):
    """Цвет свечения: у Галереи три краски чередуются, у остальных — один тон с перепадами."""
    if p is THEMES["gallery"]:
        return p["glow"][k % 3]
    return p["glow"][i]


def bricks(p, rnd):
    img = new()
    grain(img, p, rnd)
    for row, y0 in enumerate((0, 4, 8, 12)):
        off = 0 if row % 2 == 0 else 4
        for bx in range(off, off + 16, 8):
            shade = rnd.randint(1, 3)
            for x in range(bx, bx + 8):
                for y in range(y0, y0 + 4):
                    X = x % 16
                    if y == y0 + 3 or x == bx + 7:
                        c = p["mortar"]
                    elif y == y0:
                        c = p["stone"][5] if rnd.random() < .55 else p["stone"][4]
                    elif x == bx:
                        c = p["stone"][4]
                    else:
                        c = p["stone"][min(4, max(1, shade + rnd.choice((-1, 0, 0, 1))))]
                    img.putpixel((X, y), c)
    return img


def tiles(p, rnd):
    img = new()
    for (x0, y0) in ((0, 0), (8, 0), (0, 8), (8, 8)):
        grain(img, p, rnd, (4, 4, 2, 1) if (x0 + y0) % 16 == 0 else (1, 3, 4, 3), (x0, y0, x0 + 8, y0 + 8))
        bevel(img, p, x0, y0, x0 + 8, y0 + 8)
    return img


def panel(p, rnd):
    img = new()
    grain(img, p, rnd, (3, 5, 2, 0))
    bevel(img, p, 0, 0, 16, 16)
    for i in range(3, 13):
        img.putpixel((i, 3), p["stone"][0])
        img.putpixel((3, i), p["stone"][0])
        img.putpixel((i, 12), p["stone"][5])
        img.putpixel((12, i), p["stone"][5])
    for (x, y) in ((1, 1), (14, 1), (1, 14), (14, 14)):
        img.putpixel((x, y), p["trim"][2])
    return img


SIGNS = {  # знак темы 8 × 8 (геймкарта: полумесяц, солнце, звезда, палитра, печать)
    "void": ["..###...", ".##.....", "##......", "##......", "##....#.", "##...##.", ".#####..", "..###..."],
    "citadel": ["#..##..#", ".#....#.", "..####..", "#.####.#", "#.####.#", "..####..", ".#....#.", "#..##..#"],
    "star": ["...##...", "...##...", "..####..", "########", "########", "..####..", "...##...", "...##..."],
    "gallery": ["..####..", ".######.", "##.##.##", "########", "##.#####", "######..", ".####...", "..###..."],
    "pact": ["..####..", ".#....#.", "#..##..#", "#.#..#.#", "#.#..#.#", "#..##..#", ".#....#.", "..####.."],
}


def chiseled(name, p, rnd):
    img, glow = new(), new()
    grain(img, p, rnd, (4, 4, 2, 0))
    bevel(img, p, 0, 0, 16, 16)
    for i in range(2, 14):
        for q in ((i, 2), (2, i)):
            img.putpixel(q, p["trim"][1])
        for q in ((i, 13), (13, i)):
            img.putpixel(q, p["trim"][0])
    for q in ((2, 2), (13, 2), (2, 13), (13, 13)):
        img.putpixel(q, p["trim"][2])
    for y in range(3, 13):
        for x in range(3, 13):
            img.putpixel((x, y), p["stone"][0] if rnd.random() < .7 else p["stone"][1])
    k = 0
    for y, row in enumerate(SIGNS[name]):
        for x, ch in enumerate(row):
            if ch == "#":
                k += 1
                glow.putpixel((4 + x, 4 + y), g(p, 2 if (x + y) % 3 else 3, (x + y * 2) // 3) if rnd.random() < .85 else p["glow"][3])
    return img, glow


def pillar(p, rnd):
    side, glow, top = new(), new(), new()
    grain(side, p, rnd, (3, 4, 2, 1))
    for y in range(16):
        for x, c in ((0, 5), (1, 4), (4, 0), (5, 5), (10, 5), (11, 0), (14, 1), (15, 0)):
            side.putpixel((x, y), p["stone"][c])
        for x in (7, 8):
            side.putpixel((x, y), p["stone"][0])
        if y % 8 not in (0, 7):
            glow.putpixel((7 + (y // 2) % 2, y), g(p, 1 + (y % 3 == 0), y // 3))
            if y % 4 == 2:
                glow.putpixel((8 - (y // 2) % 2, y), g(p, 2, y // 3))
    grain(top, p, rnd, (3, 4, 2, 1))
    bevel(top, p, 0, 0, 16, 16)
    for i in range(3, 13):
        for q in ((i, 3), (3, i), (i, 12), (12, i)):
            top.putpixel(q, p["trim"][1 if (i % 5) else 2])
    for y in range(5, 11):
        for x in range(5, 11):
            top.putpixel((x, y), p["stone"][0])
    return side, glow, top


def inlay(p, rnd):
    """Как верх Камня алтаря: ромб через середины сторон — соседние плиты складываются в узор."""
    top, glow, side = new(), new(), new()
    grain(top, p, rnd, (2, 4, 3, 1))
    bevel(top, p, 0, 0, 16, 16)
    for i in range(8):
        for n, (x, y) in enumerate(((7 - i, i), (8 + i, i), (7 - i, 15 - i), (8 + i, 15 - i))):
            glow.putpixel((x, y), g(p, 1 if i % 3 else 2, n))
    for q in ((7, 7), (8, 7), (7, 8), (8, 8)):
        glow.putpixel(q, g(p, 2, q[0] + q[1]))
    glow.putpixel((7, 7), p["glow"][3])
    grain(side, p, rnd, (2, 4, 3, 1))
    for x in range(16):
        side.putpixel((x, 0), p["stone"][5])
        side.putpixel((x, 1), p["trim"][1 if x % 4 else 2])
        side.putpixel((x, 7), p["mortar"])
        side.putpixel((x, 15), p["stone"][0])
    for (x0, y0, y1) in ((5, 2, 7), (12, 8, 15)):
        for y in range(y0, y1):
            side.putpixel((x0, y), p["mortar"])
    return top, glow, side


def crystal_px(p, rnd, w=16, h=16, n=12):
    img = Image.new("RGBA", (w, h))
    pal = p["glow"]
    cs = [(rnd.randint(0, w - 1), rnd.randint(0, h - 1), rnd.choices(range(3), (3, 4, 2))[0]) for _ in range(n)]

    def dist(c, x, y):
        dx, dy = abs(c[0] - x), abs(c[1] - y)
        return min(dx, w - dx) ** 2 + min(dy, h - dy) ** 2

    for y in range(h):
        for x in range(w):
            i, c = min(enumerate(cs), key=lambda t: dist(t[1], x, y))
            col = pal[c[2]] if p is not THEMES["gallery"] else pal[i % 3]
            f = .78 if rnd.random() < .2 else 1
            img.putpixel((x, y), tuple(int(v * f) for v in col[:3]) + (255,))
    for d in range(-1, 3):
        for x in range(w):
            y = x + d * 7 - 2
            if 0 <= y < h and rnd.random() < .4:
                img.putpixel((x, y), pal[3] if d == 0 else tuple(min(255, int(v * 1.25 + 20)) for v in img.getpixel((x, y))[:3]) + (255,))
    return img


def lamp(p, rnd):
    img, glow = new(), new()
    grain(img, p, rnd)
    bevel(img, p, 0, 0, 16, 16)
    cr = crystal_px(p, rnd)
    for y in range(3, 13):
        for x in range(3, 13):
            glow.putpixel((x, y), cr.getpixel((x, y)))
    for i in range(2, 14):
        for q in ((i, 2), (2, i), (i, 13), (13, i)):
            img.putpixel(q, p["trim"][1 if i % 4 else 2])
    for i in range(3, 13):  # перекрестие оправы
        if i not in (7, 8):
            for q in ((i, 7), (7, i)):
                glow.putpixel(q, (0, 0, 0, 0))
                img.putpixel(q, p["trim"][0])
    return img, glow


def core(p, rnd):
    """Сердечник многоблочных построек: круг в оправе, свет бежит по кольцу (4 кадра)."""
    img = new()
    grain(img, p, rnd, (4, 4, 1, 0))
    bevel(img, p, 0, 0, 16, 16)
    ring = [(x, y) for y in range(16) for x in range(16) if 4.2 <= ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** .5 < 6.2]
    for q in ring:
        img.putpixel(q, p["trim"][1 if (q[0] + q[1]) % 3 else 2])
    for y in range(4, 12):
        for x in range(4, 12):
            if ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** .5 < 4.2:
                img.putpixel((x, y), p["mortar"])
    for q in ((0, 0), (15, 0), (0, 15), (15, 15), (1, 1), (14, 1), (1, 14), (14, 14)):
        img.putpixel(q, p["trim"][1])
    frames = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
    import math
    for f in range(4):
        for y in range(16):
            for x in range(16):
                r = math.hypot(x - 7.5, y - 7.5)
                if r < 1.6:
                    c = p["glow"][3]
                elif r < 4.2:
                    a = (math.atan2(y - 7.5, x - 7.5) / math.tau * 4 + r * .35 - f) % 1
                    if a > .62:
                        continue
                    c = g(p, 2 if a < .25 else 1, int(a * 5) + f)
                else:
                    continue
                frames.putpixel((x, f * 16 + y), c)
    return img, frames


def grate(p, rnd):
    img = new()
    for y in range(16):
        for x in (1, 5, 9, 13):
            img.putpixel((x, y), p["trim"][2 if y % 6 == 0 else 1])
            img.putpixel((x + 1, y), p["trim"][0])
    for y in (2, 13):
        for x in range(16):
            img.putpixel((x, y), p["trim"][1])
            img.putpixel((x, y + 1 if y == 2 else y - 1), p["trim"][0])
    for x in (3, 11):
        for y in (7, 8):
            img.putpixel((x, y), p["trim"][2])
            img.putpixel((x + 1, y), p["trim"][1])
    return img


# ===== Ядро Врат Склада и инструменты строителя =====

TOOLS = {  # значок 10 × 10: # — свечение, + — самое яркое
    "storage_gate": ["##########", "#........#", "#.######.#", "#.#....#.#", "#.#.++.#.#", "#.#.++.#.#", "#.#....#.#", "#.#....#.#", "#.#....#.#", "###....###"],
    "structure_constructor": ["+##....##+", "#........#", "#........#", "...####...", "...#++#...", "...#++#...", "...####...", "#........#", "#........#", "+##....##+"],
    "loot_cache": ["..........", ".########.", "##......##", "#........#", "####++####", "#...++...#", "#...##...#", "#........#", "##########", ".........."],
    "spawn_point": ["....++....", "...####...", "..#....#..", ".#.#..#.#.", "+#......#+", "+#......#+", ".#.#..#.#.", "..#....#..", "...####...", "....++...."],
}


def tool(name, p, rnd):
    img, glow = new(), new()
    grain(img, p, rnd, (4, 4, 1, 0))
    bevel(img, p, 0, 0, 16, 16)
    for i in range(2, 14):
        for q in ((i, 2), (2, i)):
            img.putpixel(q, p["trim"][2])
        for q in ((i, 13), (13, i)):
            img.putpixel(q, p["trim"][1])
    for y in range(3, 13):
        for x in range(3, 13):
            img.putpixel((x, y), p["mortar"])
            ch = TOOLS[name][y - 3][x - 3]
            if ch != ".":
                glow.putpixel((x, y), p["glow"][3] if ch == "+" else p["glow"][2 if (x + y) % 4 else 1])
    return img, glow


def tools():
    """Инструменты одного облика, но разного цвета: в руках и в мире их не спутать."""
    for name, theme in (("storage_gate", "void"), ("structure_constructor", "citadel"), ("loot_cache", "gallery_gold"), ("spawn_point", "red")):
        p = dict(THEMES["void"])
        if theme == "citadel":
            p.update(trim=ramp("1f3f66", "2f6aa8", "6ab8f0"), glow=THEMES["citadel"]["glow"])
        elif theme == "gallery_gold":
            p.update(trim=ramp("6a4a18", "a87a28", "e8bc58"), glow=ramp("b87418", "f0a830", "ffd870", "fff8d8"))
        elif theme == "red":
            p.update(trim=ramp("5a1a24", "922a38", "d85868"), glow=ramp("a01828", "e83848", "ff7880", "ffe0e0"))
        a, b = tool(name, p, random.Random(name))
        tex(name, a)
        tex(name + "_glow", b)
        model(name, {"parent": T("template/cube_glow"), "textures": {"particle": T(name), "all": T(name), "glow": T(name + "_glow")}})
        state(name, {"variants": {f"facing={f}": {"model": T(name), **({"y": y} if y else {})} for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}})
        item(name)
    loot("storage_gate")
    put(os.path.join(D, "recipe", "storage_gate.json"), {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["LPL", "SCS", "SSS"],
        "key": {"L": {"item": "moon_dark:void_lamp"}, "P": {"item": "moon_dark:void_pearl"}, "C": {"item": "moon_dark:void_core"}, "S": {"item": "moon_dark:void_altar_stone"}},
        "result": {"id": "moon_dark:storage_gate", "count": 1}})


# ===== Файлы =====

def put(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


def tex(name, img):
    img.save(os.path.join(A, "textures", "block", name + ".png"), optimize=True)


def T(n):
    return "moon_dark:block/" + n


def model(name, obj):
    put(os.path.join(A, "models", "block", name + ".json"), obj)


def state(name, obj):
    put(os.path.join(A, "blockstates", name + ".json"), obj)


def item(name, parent=None, obj=None):
    put(os.path.join(A, "models", "item", name + ".json"), obj or {"parent": T(parent or name)})


def cube(name, textures, parent="minecraft:block/cube_all"):
    model(name, {"parent": parent, "textures": textures})
    state(name, {"variants": {"": {"model": T(name)}}})
    item(name)


LIGHT = {"block_light": 15, "sky_light": 15}
DIRS = ("down", "up", "north", "south", "west", "east")


def templates():
    """Куб с основой и светящимся слоем поверх."""
    def layer(t, light, only=None):
        e = {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {d: {"texture": t(d), "cullface": d} for d in DIRS if only is None or d in only}}
        if light:
            e["neoforge_data"] = LIGHT
            e["shade"] = False
        return e
    model("template/cube_glow", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
                                 "elements": [layer(lambda d: "#all", False), layer(lambda d: "#glow", True)]})
    model("template/column_glow", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
                                   "elements": [layer(lambda d: "#end" if d in ("up", "down") else "#side", False),
                                                layer(lambda d: "#glow", True, ("north", "south", "west", "east"))]})
    model("template/top_glow", {"parent": "minecraft:block/block", "render_type": "minecraft:cutout",
                                "elements": [layer(lambda d: "#top" if d == "up" else "#side", False), layer(lambda d: "#glow", True, ("up",))]})


def stairs(name, t):
    x = {"bottom": T(t), "top": T(t), "side": T(t)}
    model(name, {"parent": "minecraft:block/stairs", "textures": x})
    model(name + "_inner", {"parent": "minecraft:block/inner_stairs", "textures": x})
    model(name + "_outer", {"parent": "minecraft:block/outer_stairs", "textures": x})
    v = {}
    rot = {"east": 0, "south": 90, "west": 180, "north": 270}
    for f, r in rot.items():
        for half in ("bottom", "top"):
            for shape in ("straight", "inner_left", "inner_right", "outer_left", "outer_right"):
                y = r
                if half == "bottom" and shape.endswith("left"):
                    y -= 90
                if half == "top" and shape.endswith("right"):
                    y += 90
                e = {"model": T(name + ("" if shape == "straight" else "_" + shape.split("_")[0]))}
                if half == "top":
                    e["x"] = 180
                if y % 360:
                    e["y"] = y % 360
                if "x" in e or "y" in e:
                    e["uvlock"] = True
                v[f"facing={f},half={half},shape={shape}"] = e
    state(name, {"variants": v})
    item(name)


def slab(name, t):
    x = {"bottom": T(t), "top": T(t), "side": T(t)}
    model(name, {"parent": "minecraft:block/slab", "textures": x})
    model(name + "_top", {"parent": "minecraft:block/slab_top", "textures": x})
    state(name, {"variants": {"type=bottom": {"model": T(name)}, "type=top": {"model": T(name + "_top")}, "type=double": {"model": T(t)}}})
    item(name)


def wall(name, t):
    for s, par in (("_post", "template_wall_post"), ("_side", "template_wall_side"), ("_side_tall", "template_wall_side_tall"), ("_inventory", "wall_inventory")):
        model(name + s, {"parent": "minecraft:block/" + par, "textures": {"wall": T(t)}})
    parts = [{"when": {"up": "true"}, "apply": {"model": T(name + "_post")}}]
    for i, d in enumerate(("north", "east", "south", "west")):
        for h, s in (("low", "_side"), ("tall", "_side_tall")):
            a = {"model": T(name + s), "uvlock": True}
            if i:
                a["y"] = i * 90
            parts.append({"when": {d: h}, "apply": a})
    state(name, {"multipart": parts})
    item(name, name + "_inventory")


def pane(name):
    for s in ("post", "side", "side_alt", "noside", "noside_alt"):
        model(f"{name}_{s}", {"parent": "minecraft:block/template_glass_pane_" + s, "render_type": "minecraft:cutout",
                              "textures": {"pane": T(name), "edge": T(name)}})
    parts = [{"apply": {"model": T(name + "_post")}}]
    for d, m, y in (("north", "side", 0), ("east", "side", 90), ("south", "side_alt", 0), ("west", "side_alt", 90)):
        parts.append({"when": {d: "true"}, "apply": {"model": T(f"{name}_{m}"), **({"y": y} if y else {})}})
    for d, m, y in (("north", "noside", 0), ("east", "noside_alt", 0), ("south", "noside_alt", 90), ("west", "noside", 270)):
        parts.append({"when": {d: "false"}, "apply": {"model": T(f"{name}_{m}"), **({"y": y} if y else {})}})
    state(name, {"multipart": parts})
    item(name, obj={"parent": "minecraft:item/generated", "textures": {"layer0": T(name)}})


def pedestal(name, t):
    def box(a, b, tx, light=False, cull=None):
        e = {"from": a, "to": b, "faces": {d: {"texture": tx} for d in DIRS}}
        if cull:
            e["faces"][cull]["cullface"] = cull
        if light:
            e["neoforge_data"] = LIGHT
            e["shade"] = False
        return e
    model(name, {"parent": "minecraft:block/block", "textures": {"particle": T(t + "_bricks"), "brick": T(t + "_bricks"), "panel": T(t + "_panel"), "glow": T(t + "_crystal")},
                 "elements": [box([1, 0, 1], [15, 3, 15], "#brick", cull="down"), box([3, 3, 3], [13, 4, 13], "#panel"),
                              box([5, 4, 5], [11, 11, 11], "#brick"), box([4.5, 6.5, 4.5], [11.5, 8, 11.5], "#glow", True),
                              box([3, 11, 3], [13, 13, 13], "#panel"), box([1, 13, 1], [15, 16, 15], "#brick", cull="up")]})
    state(name, {"variants": {"": {"model": T(name)}}})
    item(name)


def loot(name, slab_block=False):
    e = {"type": "minecraft:item", "name": "moon_dark:" + name}
    if slab_block:
        e["functions"] = [{"function": "minecraft:set_count", "count": 2, "add": False, "conditions": [
            {"condition": "minecraft:block_state_property", "block": "moon_dark:" + name, "properties": {"type": "double"}}]},
            {"function": "minecraft:explosion_decay"}]
    put(os.path.join(D, "loot_table", "blocks", name + ".json"), {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [e], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})


def recipe(name, obj):
    put(os.path.join(D, "recipe", "theme", name + ".json"), obj)


def shaped(name, pattern, key, count, out=None):
    recipe(name, {"type": "minecraft:crafting_shaped", "category": "building", "pattern": pattern,
                  "key": {k: ({"tag": v[1:]} if v.startswith("#") else {"item": v}) for k, v in key.items()},
                  "result": {"id": "moon_dark:" + (out or name), "count": count}})


NAMES = [  # суффикс, русское имя, английское, выход камнереза из кирпичей (0 — только крафт)
    ("bricks", "Кирпичи {}", "{} Bricks", 0), ("bricks_stairs", "Ступени из кирпичей {}", "{} Brick Stairs", 1),
    ("bricks_slab", "Плита из кирпичей {}", "{} Brick Slab", 2), ("bricks_wall", "Ограда {}", "{} Brick Wall", 1),
    ("tiles", "Плитка {}", "{} Tiles", 1), ("tiles_stairs", "Ступени из плитки {}", "{} Tile Stairs", 1),
    ("tiles_slab", "Плита из плитки {}", "{} Tile Slab", 2), ("panel", "Панель {}", "{} Panel", 1),
    ("chiseled", "Резной камень {}", "Chiseled {} Stone", 1), ("pillar", "Колонна {}", "{} Pillar", 1),
    ("inlay", "Узорный камень {}", "Inlaid {} Stone", 1), ("pedestal", "Постамент {}", "{} Pedestal", 1),
    ("crystal", "Кристалл {}", "{} Crystal Block", 0), ("lamp", "Светильник {}", "{} Lamp", 0),
    ("core", "Сердечник {}", "{} Core", 0), ("grate", "Решётка {}", "{} Grate", 0),
]


def main():
    templates()
    tools()
    lang_ru, lang_en, blocks, walls, slabs, stair_ids = {}, {}, [], [], [], []
    for t, p in THEMES.items():
        r = random.Random(p["seed"] * 1000)
        tex(t + "_bricks", bricks(p, r))
        tex(t + "_tiles", tiles(p, r))
        tex(t + "_panel", panel(p, r))
        a, b = chiseled(t, p, r); tex(t + "_chiseled", a); tex(t + "_chiseled_glow", b)
        a, b, c = pillar(p, r); tex(t + "_pillar", a); tex(t + "_pillar_glow", b); tex(t + "_pillar_top", c)
        a, b, c = inlay(p, r); tex(t + "_inlay_top", a); tex(t + "_inlay_glow", b); tex(t + "_inlay_side", c)
        a, b = lamp(p, r); tex(t + "_lamp", a); tex(t + "_lamp_glow", b)
        a, b = core(p, r); tex(t + "_core", a); tex(t + "_core_glow", b)
        put(os.path.join(A, "textures", "block", t + "_core_glow.png.mcmeta"), {"animation": {"frametime": 6}})
        tex(t + "_crystal", crystal_px(p, r))
        tex(t + "_grate", grate(p, r))

        for n in ("bricks", "tiles", "panel", "crystal"):
            cube(f"{t}_{n}", {"all": T(f"{t}_{n}")})
        for n in ("chiseled", "lamp", "core"):
            cube(f"{t}_{n}", {"particle": T(f"{t}_{n}"), "all": T(f"{t}_{n}"), "glow": T(f"{t}_{n}_glow")}, T("template/cube_glow"))
        cube(f"{t}_inlay", {"particle": T(f"{t}_inlay_side"), "top": T(f"{t}_inlay_top"), "side": T(f"{t}_inlay_side"), "glow": T(f"{t}_inlay_glow")}, T("template/top_glow"))
        n = f"{t}_pillar"
        model(n, {"parent": T("template/column_glow"), "textures": {"particle": T(n), "side": T(n), "end": T(n + "_top"), "glow": T(n + "_glow")}})
        state(n, {"variants": {"axis=y": {"model": T(n)}, "axis=z": {"model": T(n), "x": 90}, "axis=x": {"model": T(n), "x": 90, "y": 90}}})
        item(n)
        stairs(f"{t}_bricks_stairs", f"{t}_bricks"); slab(f"{t}_bricks_slab", f"{t}_bricks"); wall(f"{t}_bricks_wall", f"{t}_bricks")
        stairs(f"{t}_tiles_stairs", f"{t}_tiles"); slab(f"{t}_tiles_slab", f"{t}_tiles")
        pane(f"{t}_grate"); pedestal(f"{t}_pedestal", t)

        B = f"moon_dark:{t}_bricks"
        shaped(f"{t}_bricks", ["SSS", "SDS", "SSS"], {"S": "#minecraft:stone_bricks" if t != "void" else "minecraft:polished_blackstone_bricks", "D": p["dye"]}, 8)
        shaped(f"{t}_crystal", ["AA", "AD"], {"A": "minecraft:amethyst_shard", "D": p["dye"]}, 2)
        shaped(f"{t}_lamp", [" B ", "BCB", " B "], {"B": B, "C": f"moon_dark:{t}_crystal"}, 4)
        shaped(f"{t}_core", ["BGB", "GCG", "BGB"], {"B": B, "G": "minecraft:gold_ingot", "C": f"moon_dark:{t}_crystal"}, 1)
        shaped(f"{t}_grate", ["III", "IBI", "III"], {"I": "minecraft:iron_bars", "B": B}, 8)
        for s, ru, en, cut in NAMES:
            n = f"{t}_{s}"
            blocks.append("moon_dark:" + n)
            lang_ru["block.moon_dark." + n] = ru.format(p["ru"])
            lang_en["block.moon_dark." + n] = en.format(p["en"])
            loot(n, s.endswith("slab"))
            if s.endswith("wall"): walls.append("moon_dark:" + n)
            if s.endswith("slab"): slabs.append("moon_dark:" + n)
            if s.endswith("stairs"): stair_ids.append("moon_dark:" + n)
            if cut:
                recipe(n + "_stonecutting", {"type": "minecraft:stonecutting", "ingredient": {"item": B}, "result": {"id": "moon_dark:" + n, "count": cut}})
    put(os.path.join(D, "tags", "block", "theme_blocks.json"), {"values": blocks})
    for f in ("block", "item"):
        put(os.path.join(MC, f, "walls.json"), {"values": walls})
        put(os.path.join(MC, f, "slabs.json"), {"values": slabs})
        put(os.path.join(MC, f, "stairs.json"), {"values": stair_ids})
    for f in (os.path.join(MC, "block", "mineable", "pickaxe.json"),):
        d = json.load(open(f, encoding="utf-8"))
        d["values"] = [v for v in d["values"] if v not in ("#moon_dark:theme_blocks", "moon_dark:storage_gate")] + ["#moon_dark:theme_blocks", "moon_dark:storage_gate"]
        put(f, d)
    for lang, add in (("ru_ru", lang_ru), ("en_us", lang_en)):
        f = os.path.join(A, "lang", lang + ".json")
        d = json.load(open(f, encoding="utf-8"))
        d.update(add)
        put(f, d)
    print(len(blocks), "блоков")


if __name__ == "__main__":
    main()
