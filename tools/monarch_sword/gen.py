"""
Облики «Чёрной Луны»: модели, текстуры с анимированным свечением и иконки.

    python tools/monarch_sword/gen.py [превью.png]

Меч стоит вдоль y, лезвие — плоскость xy, рукоять в кулаке на высоте 11 (как у прежней модели).
Каждая грань получает своё место на текстуре: 2 пикселя на единицу.
"""
import json
import math
import os
import random
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "geo_view"))
import view  # noqa: E402

A = "src/main/resources/assets/moon_dark/"
K, TEX, FRAMES = 2, 256, 12
INK, BLACK, COAL, STEEL, RIM, SHINE = (9, 7, 14), (19, 15, 27), (31, 25, 43), (46, 38, 62), (72, 60, 95), (112, 96, 142)
DEEP, VIOLET, BRIGHT, HOT = (70, 22, 150), (128, 58, 236), (184, 118, 255), (240, 222, 255)


def mix(a, b, t):
    t = max(0, min(1, t))
    return tuple(a[i] + (b[i] - a[i]) * t for i in range(3))


class Sword:
    def __init__(self, seed):
        self.r = random.Random(seed)
        self.bones = {}
        self.im = np.zeros((TEX, TEX, 4), "uint8")
        self.glow = np.zeros((TEX, TEX, 3))  # цвет, у чёрного свечения нет
        self.phase = np.zeros((TEX, TEX))
        self.x = self.y = self.row = 0

    def bone(self, name, pivot=(0, 11, 0), parent=None):
        self.bones[name] = {"name": name, "pivot": list(pivot), "cubes": [], **({"parent": parent} if parent else {})}
        return name

    def place(self, w, h):
        if self.x + w > TEX:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        assert self.y + h <= TEX, "Текстура переполнена"
        at = self.x, self.y
        self.x, self.row = self.x + w, max(self.row, h)
        return at

    def cube(self, bone, cx, y, cz, w, h, d, paint, rot=0, pivot=None):
        """Брусок с серединой cx, cz и низом y. paint(грань, u 0…1, v 0…1 снизу вверх) → (цвет, свечение 0…1)."""
        o = [cx - w / 2, y, cz - d / 2]
        uv = {}
        for face, (fw, fh) in {"north": (w, h), "south": (w, h), "east": (d, h), "west": (d, h), "up": (w, d), "down": (w, d)}.items():
            pw, ph = max(1, math.ceil(fw * K)), max(1, math.ceil(fh * K))
            px, py = self.place(pw, ph)
            for i in range(pw):
                for j in range(ph):
                    c, g = paint(face, (i + 0.5) / pw, 1 - (j + 0.5) / ph)
                    n = self.r.uniform(0.93, 1.07) if not g else 1
                    self.im[py + j, px + i] = (*[int(max(0, min(255, q * n))) for q in c], 255)
                    if g:
                        self.glow[py + j, px + i] = np.array(c) * g
                        self.phase[py + j, px + i] = (y + (1 - (j + 0.5) / ph) * h) / 60
            uv[face] = {"uv": [px / K, py / K], "uv_size": [pw / K, ph / K]}
        c = {"origin": [round(v, 3) for v in o], "size": [w, h, d], "uv": uv}
        if rot:
            c["rotation"] = [0, 0, -rot]
            c["pivot"] = list(pivot or (cx, y + h / 2, cz))
        self.bones[bone]["cubes"].append(c)

    def save(self, name):
        geo = {"format_version": "1.12.0", "minecraft:geometry": [{"description": {
            "identifier": f"geometry.{name}", "texture_width": TEX // K, "texture_height": TEX // K,
            "visible_bounds_width": 4, "visible_bounds_height": 6, "visible_bounds_offset": [0, 2, 0]}, "bones": list(self.bones.values())}]}
        json.dump(geo, open(A + f"geo/{name}.geo.json", "w"), separators=(",", ":"))
        # GeckoLib требует от текстуры и свечения одного размера, поэтому основа повторена на каждый кадр
        Image.fromarray(np.vstack([self.im] * FRAMES), "RGBA").save(A + f"textures/item/{name}.png", optimize=True)
        json.dump({"animation": {"frametime": 2, "width": TEX, "height": TEX}}, open(A + f"textures/item/{name}.png.mcmeta", "w"))
        Image.fromarray(self.im, "RGBA").save(os.path.join(SCRATCH, name + "_b.png"))
        # Свечение переливается вдоль клинка: волна поднимается от рукояти к острию
        frames = []
        on = self.glow.sum(2) > 0
        for f in range(FRAMES):
            wave = 0.5 + 0.5 * np.cos(2 * math.pi * (self.phase * 1.5 - f / FRAMES))
            k = (0.86 + 0.14 * wave)[..., None]
            rgb = self.glow * k + 60 * (wave[..., None] ** 6) * on[..., None]
            frames.append(np.dstack([np.clip(rgb, 0, 255), on * 255]).astype("uint8"))
        Image.fromarray(np.vstack(frames), "RGBA").save(A + f"textures/item/{name}_glowmask.png", optimize=True)
        json.dump({"animation": {"frametime": 2, "width": TEX, "height": TEX}}, open(A + f"textures/item/{name}_glowmask.png.mcmeta", "w"))
        Image.fromarray(frames[0], "RGBA").save(os.path.join(SCRATCH, name + "_g.png"))
        return geo


# ===== Покраска =====

def metal(lo=BLACK, hi=STEEL, edge=RIM):
    def p(face, u, v):
        if face in ("east", "west"):
            return mix(edge, SHINE, v * 0.4), 0
        c = mix(lo, hi, 0.25 + 0.5 * v + 0.35 * (u - 0.5))
        return (mix(c, edge, 0.75) if u < 0.12 or u > 0.88 else c), 0
    return p


def edged(side, lo=INK, hi=COAL):
    """Половина клинка: к режущей кромке (side: −1 слева, 1 справа) светлеет полосой заточки."""
    def p(face, u, v):
        if face not in ("north", "south"):
            return RIM, 0
        k = u if (side < 0) == (face == "north") else 1 - u  # 0 — кромка
        if k < 0.16:
            return mix(SHINE, (170, 150, 205), v), 0
        if k < 0.4:
            return mix(RIM, STEEL, (k - 0.16) / 0.24), 0
        return mix(hi, lo, (k - 0.4) / 0.6), 0
    return p


def energy(a=BRIGHT, b=HOT):
    def p(face, u, v):
        k = 1 - abs(u - 0.5) * 2
        return mix(a, b, k ** 1.4), 1
    return p


def leather(face, u, v):
    band = (v * 9 + u * 1.2) % 1
    return (mix(DEEP, INK, 0.45) if band < 0.25 else mix(INK, COAL, band)), 0


def gem(face, u, v):
    k = math.hypot(u - 0.42, v - 0.6)
    return mix(HOT, DEEP, k * 1.7), 1


def tip(s, b, x, y, w, h, d=1.2, steps=6):
    """Острие уступами; светлые кромки с обеих сторон, по середине — тонкий свет."""
    for i in range(steps):
        k = w * (1 - i / steps)
        s.cube(b, x, y + h * i / steps, 0, round(k, 2), h / steps, d, lambda f, u, v: (SHINE if (u < 0.2 or u > 0.8) and f in ("north", "south") else mix(RIM, COAL, 1 - abs(u - 0.5) * 2), 0))
    s.cube(b, x, y, 0, 0.6, h * 0.6, d + 0.3, energy(VIOLET, BRIGHT))


def grip(s, b, lo=4, hi=15, w=2):
    s.cube(b, 0, lo, 0, w, hi - lo, 2, leather)
    s.cube(b, 0, lo + 2.6, 0, w + 0.5, 0.8, 2.5, metal())
    s.cube(b, 0, hi - 2.6, 0, w + 0.5, 0.8, 2.5, metal())


# ===== Облики =====

def eclipse():
    """Затмение: два чёрных лезвия расходятся вокруг столба света, гарда — кольцо затмения."""
    s = Sword(1)
    b = s.bone("sword")
    grip(s, b)
    s.cube(b, 0, 1.6, 0, 3, 3, 3, metal(), 45)
    s.cube(b, 0, 2.3, 0, 1.6, 1.6, 3.4, gem, 45)
    # Кольцо из восьми дуг вокруг ядра
    cy, R = 20.5, 5.2
    for i in range(12):
        a = math.radians(i * 30 + 15)
        s.cube(b, math.sin(a) * R, cy + math.cos(a) * R - 1.45, 0, 2, 2.9, 2.4 if i % 3 else 2.8, metal(BLACK, STEEL), -math.degrees(a) + 90)
    s.cube(b, 0, cy - 2, 0, 4, 4, 1.6, gem, 45)
    s.cube(b, 0, cy - 2.6, 0, 1, 5.2, 0.6, energy())
    # Рога полумесяца
    for k in (-1, 1):
        s.cube(b, k * 7.6, 18, 0, 2, 7, 1.6, metal(), -k * 26)
        s.cube(b, k * 9.3, 23.4, 0, 1.4, 5, 1.2, metal(COAL, RIM), k * 6)
    # Клинки
    for k in (-1, 1):
        s.cube(b, k * 2.3, 25, 0, 2.6, 24, 1.2, edged(k))
        s.cube(b, k * 2.0, 48.6, 0, 2.4, 6.4, 1.1, edged(k), k * 7)
        for j, y in enumerate((29, 36, 43)):
            s.cube(b, k * 3.9, y, 0, 1.4, 2.6, 0.9, metal(COAL, RIM), k * 32)
    s.cube(b, 0, 25, 0, 1.6, 26, 1.5, energy(VIOLET, HOT))
    s.cube(b, 0, 50.5, 0, 0.9, 5, 1.4, energy(BRIGHT, HOT))
    tip(s, b, 0, 53.6, 3.6, 6.4, 1.2)
    return s


def crescent():
    """Полумесяц: изогнутый однолезвийный клинок, свет течёт по выпуклой кромке."""
    s = Sword(2)
    b = s.bone("sword")
    grip(s, b, 3, 15, 1.9)
    s.cube(b, -0.6, 0.6, 0, 1.6, 3.4, 2.2, metal(), 24)
    s.cube(b, -1.6, -0.9, 0, 1.2, 2.6, 1.6, metal(COAL, RIM), 48)
    # Гарда — два клыка разной длины
    s.cube(b, 0, 14.8, 0, 5, 2, 2.8, metal())
    s.cube(b, 0, 15.1, 0, 1.5, 1.5, 3.2, gem, 45)
    s.cube(b, 3.9, 15.4, 0, 4.6, 1.6, 1.8, metal(), 26)
    s.cube(b, 6.7, 17.6, 0, 3.4, 1.1, 1.3, metal(COAL, RIM), 56)
    s.cube(b, -3.2, 13.5, 0, 3.4, 1.5, 1.8, metal(), 28)
    n, x, y = 15, 0.0, 16.6
    for i in range(n):
        t = i / (n - 1)
        a = -7 + 40 * t ** 1.25  # изгиб влево к острию
        w = 4.4 + 1.6 * math.sin(math.pi * min(1, t * 1.15)) - 3.6 * max(0, t - 0.72) / 0.28
        L = 3.0
        r = math.radians(a)
        dx, dy = -math.sin(r), math.cos(r)
        cx, cyy = x + dx * L / 2, y + dy * L / 2
        nx, ny = math.cos(r), math.sin(r)  # вправо — выпуклая сторона
        s.cube(b, cx, cyy - (L + 0.5) / 2, 0, round(w, 2), L + 0.5, 1.2, edged(-1, INK, STEEL), a)
        e = w / 2 + 0.35
        s.cube(b, cx + nx * e, cyy + ny * e - (L + 0.4) / 2, 0, 1.1, L + 0.4, 1.3, energy(VIOLET, HOT), a)
        if i in (3, 6, 9):  # зубья на обухе
            s.cube(b, cx - nx * (w / 2 + 0.5), cyy - ny * (w / 2 + 0.5) - 1.3, 0, 1.6, 2.6, 0.9, metal(COAL, RIM), a + 34)
        if 1 < i < 11 and i % 2 == 0:  # руны
            s.cube(b, cx, cyy - 0.8, 0, 1, 1.6, 1.4, energy(DEEP, BRIGHT), a + 45)
        x, y = x + dx * L, y + dy * L
    s.cube(b, x - 0.7, y - 0.8, 0, 1.4, 3, 0.9, edged(-1), 40)
    s.cube(b, x - 2, y + 0.9, 0, 0.8, 2.4, 0.7, energy(BRIGHT, HOT), 48)
    return s


def shard():
    """Осколок Пустоты: расколотый клинок держит вместе только энергия, обломки парят."""
    s = Sword(3)
    b = s.bone("sword")
    grip(s, b)
    s.cube(b, 0, 1.4, 0, 2.2, 2.8, 2.2, gem, 45)
    for k in (-1, 1):
        s.cube(b, k * 1.7, 0.6, 0, 1, 3.8, 1.6, metal(), k * 22)
        s.cube(b, k * 3.4, 15.4, 0, 5.4, 1.8, 2.2, metal(), k * 30)
        s.cube(b, k * 6.4, 17.4, 0, 1.6, 5.4, 1.6, metal(COAL, RIM), -k * 14)
        s.cube(b, k * 4.2, 12.4, 0, 1.1, 3.4, 1.2, metal(COAL, RIM), k * 34)
    s.cube(b, 0, 14.6, 0, 3, 3, 3, metal(), 45)
    s.cube(b, 0, 15.2, 0, 1.8, 1.8, 3.4, gem, 45)
    s.cube(b, 0, 18, 0, 1.1, 34, 1.1, energy(VIOLET, HOT))
    # (середина x, низ, ширина, высота, поворот)
    parts = [[(-1.7, 18.6, 3.4, 9, 4, -1), (2.1, 18, 3, 6.4, -7, 1), (1.1, 23.6, 2.2, 3.2, 20, 1)],
             [(2.0, 27.4, 3.6, 8.4, 5, 1), (-2.2, 29.6, 2.8, 6, -10, -1), (-3.6, 28, 1.2, 3, 24, -1)],
             [(-1.5, 37.4, 3.4, 8, -4, -1), (2.0, 37.8, 2.6, 5.6, 12, 1), (3.9, 36.6, 1.1, 2.6, -26, 1)],
             [(0.9, 45.8, 3.2, 6.6, 7, 1), (-1.6, 46.8, 2, 4.4, -14, -1)],
             []]
    for i, group in enumerate(parts):
        n = s.bone(f"shard{i + 1}", (0, group[0][1] + 3 if group else 55, 0), "sword")
        if not group:
            tip(s, n, 0, 53, 3, 6.6, 1.2)
        for x, y, w, h, rot, side in group:
            s.cube(n, x, y, 0, w, h, 1.5 if w > 2 else 1, edged(side, INK, STEEL), rot)
            if w > 2.5 and h > 5:  # светящаяся трещина по сколу
                s.cube(n, x - side * w * 0.42, y + h * 0.12, 0, 0.5, h * 0.76, 1.7, energy(VIOLET, BRIGHT), rot, (x, y + h / 2, 0))
    return s


def crown():
    """Корона Монарха: широкий королевский клинок с рунами, гарда — корона."""
    s = Sword(4)
    b = s.bone("sword")
    grip(s, b, 4, 14.4, 2.1)
    s.cube(b, 0, 1.2, 0, 3.2, 2.8, 3, metal())
    s.cube(b, 0, 1.6, 0, 1.8, 1.8, 3.4, gem, 45)
    s.cube(b, 0, -0.4, 0, 1.4, 1.8, 1.8, metal(COAL, RIM))
    # Корона: обруч, пять зубцов, камни
    s.cube(b, 0, 14.2, 0, 13, 2.6, 3, metal(BLACK, STEEL))
    s.cube(b, 0, 14.9, 0, 13.4, 0.9, 3.3, energy(DEEP, BRIGHT))
    s.cube(b, 0, 14.2, 0, 2.6, 2.6, 3.8, gem, 45)
    for k in (-1, 1):
        s.cube(b, k * 6.6, 14.6, 0, 1.7, 7.4, 2, metal(COAL, RIM), -k * 13)
        s.cube(b, k * 7.6, 21.2, 0, 1.5, 1.5, 1.5, gem, 45)
        s.cube(b, k * 4.1, 16.4, 0, 1.5, 4.6, 2.2, metal(COAL, RIM), -k * 5)
        s.cube(b, k * 6.4, 11.6, 0, 1.4, 3, 1.8, metal(), k * 30)
        # Клинок: широкие половины сужаются уступами
        s.cube(b, k * 1.95, 16.8, 0, 2.5, 8, 1.6, edged(k))
        s.cube(b, k * 2.35, 24.6, 0, 3.3, 20, 1.4, edged(k))
        s.cube(b, k * 3.9, 23, 0, 1.5, 3.4, 1, metal(COAL, RIM), k * 38)
        s.cube(b, k * 3.9, 42.8, 0, 1.5, 3.4, 1, metal(COAL, RIM), k * 38)
        s.cube(b, k * 1.95, 44.4, 0, 2.5, 7, 1.3, edged(k), k * 5)
    s.cube(b, 0, 16.8, 0, 1.4, 34, 1, metal(INK, BLACK))
    tip(s, b, 0, 50.6, 4.8, 8.4, 1.4, 8)
    for i, y in enumerate((20, 25, 30, 35, 40, 45)):  # руны
        s.cube(b, 0, y, 0, 1.7 if i % 2 else 1.1, 1.7, 1.9, energy(DEEP, HOT), 45)
        if i % 2:
            s.cube(b, 0, y + 2.5, 0, 0.5, 2, 1.8, energy(VIOLET, BRIGHT))
        else:
            s.cube(b, 0, y + 0.6, 0, 3.2, 0.5, 1.8, energy(VIOLET, BRIGHT))
    return s


LOOKS = {"monarch_eclipse": eclipse, "monarch_crescent": crescent, "monarch_shard": shard, "monarch_crown": crown}


def base(name):
    return os.path.join(SCRATCH, name + "_b.png")


def icon(name):
    """Иконка 32 × 32: модель по диагонали, острием вправо вверх, с тёмным контуром."""
    geo = json.load(open(A + f"geo/{name}.geo.json"))["minecraft:geometry"][0]
    big = view.render(geo, base(name), None, 180, 0, 12, bg=(0, 0, 0, 0), glow=os.path.join(SCRATCH, name + "_g.png"))
    big = big.transpose(Image.FLIP_LEFT_RIGHT).rotate(-45, Image.BICUBIC, expand=True)
    big = big.crop(big.getbbox())
    side = max(big.size)
    sq = Image.new("RGBA", (side, side))
    sq.paste(big, ((side - big.width) // 2, (side - big.height) // 2))
    a = np.array(sq.convert("RGBa").resize((30, 30), Image.BOX).convert("RGBA")).astype(float)
    solid = a[..., 3] > 90
    a[..., :3] = np.clip((a[..., :3] - 20) * 1.35 + 28, 0, 255)
    out = np.zeros((32, 32, 4), "uint8")
    out[1:31, 1:31, :3] = (a[..., :3] * solid[..., None])
    out[1:31, 1:31, 3] = solid * 255
    m = out[..., 3] > 0
    ring = np.zeros_like(m)
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        ring |= np.roll(np.roll(m, dx, 1), dy, 0)
    out[ring & ~m] = (54, 24, 104, 255)
    Image.fromarray(out, "RGBA").save(A + f"textures/item/{name}_icon.png")


def models():
    """Модель предмета: в руках — GeckoLib, в окнах и рамках — иконка; облик выбирает свойство moon_dark:look."""
    hold = {"thirdperson_righthand": {"rotation": [-180, -90, -180], "translation": [0, -5.6, 1], "scale": [0.5] * 3},
            "thirdperson_lefthand": {"rotation": [-180, -90, -180], "translation": [0, -5.6, 1], "scale": [0.5] * 3},
            "firstperson_righthand": {"rotation": [-180, -62, -180], "translation": [0, -3.4, 0], "scale": [0.3] * 3},
            "firstperson_lefthand": {"rotation": [-180, -62, -180], "translation": [0, -3.4, 0], "scale": [0.3] * 3},
            "head": {"translation": [0, 6, 0], "scale": [0.6] * 3}}

    def model(name):
        flat = {"parent": "minecraft:item/generated", "textures": {"layer0": f"moon_dark:item/{name}_icon"}}
        return {"loader": "neoforge:separate_transforms", "gui_light": "front", "base": {"parent": "minecraft:builtin/entity", "display": hold},
                "perspectives": {"gui": flat, "ground": flat, "fixed": flat}}
    names = [*LOOKS, "moondark_sword"]
    for i, n in enumerate(names):
        m = model(n)
        file = n
        if i == 0:
            m["overrides"] = [{"predicate": {"moon_dark:look": j / 10}, "model": f"moon_dark:item/{'monarch_classic' if k == 'moondark_sword' else k}"} for j, k in enumerate(names) if j]
            file = "moondark_sword"
        elif n == "moondark_sword":
            file = "monarch_classic"
        json.dump(m, open(A + f"models/item/{file}.json", "w"), indent=1)


if __name__ == "__main__":
    SCRATCH = os.environ.get("TEMP", ".")
    row = []
    for name, make in LOOKS.items():
        geo = make().save(name)["minecraft:geometry"][0]
        icon(name)
        g = os.path.join(SCRATCH, name + "_g.png")
        row.append(view.render(geo, base(name), None, 0, 0, 12, glow=g))
        row.append(view.render(geo, base(name), None, -40, 12, 12, glow=g))
        row.append(Image.open(A + f"textures/item/{name}_icon.png").resize((192, 192), Image.NEAREST))
    # Иконка прежнего меча — той же обработкой
    old = Image.open(A + "textures/item/moondark_sword.png")
    old.crop((0, 0, old.width, old.width)).save(base("moondark_sword"))
    gl = Image.open(A + "textures/item/moondark_sword_glowmask.png")
    gl.crop((0, 0, gl.width, gl.width)).save(os.path.join(SCRATCH, "moondark_sword_g.png"))
    icon("moondark_sword")
    row.append(view.render(A + "geo/moondark_sword.geo.json", base("moondark_sword"), None, 0, 0, 12, glow=os.path.join(SCRATCH, "moondark_sword_g.png")))
    row.append(Image.open(A + "textures/item/moondark_sword_icon.png").resize((192, 192), Image.NEAREST))
    models()
    if len(sys.argv) > 1:
        view.row(row).save(sys.argv[1])
