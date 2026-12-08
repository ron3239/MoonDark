"""
Мобы Кастелана (этап 4.3): модели GeckoLib, анимации и текстуры по SPEC_FOR_AI.md.
Запуск: python tools/castellan_mobs/gen.py <корень ресурсов>  (обычно src/main/resources).

Для каждого моба пишется:
- geo/<имя>.geo.json — кости и кубы, только box_uv, области развёртки не пересекаются (упаковка полками);
- animations/<имя>.animation.json — idle, walk, attack и особые действия;
- textures/entity/castellan/<имя>.png и <имя>_glowmask.png — белый мрамор, золото, синие схемы;
- textures/entity/castellan/<имя>_shadow.png и _shadow_glowmask.png — взломанный облик
  (геймкарта: мрамор матово-чёрный, золото тёмно-фиолетовое, схемы светятся фиолетовым).

Текстуры — без Pillow (struct + zlib), как требует спецификация.
"""
import json
import math
import os
import random
import struct
import sys
import zlib

# ===================== PNG =====================


def write_png(path, w, h, pixels):
    raw = bytearray()
    for y in range(h):
        raw.append(0)
        for x in range(w):
            r, g, b, a = pixels[y * w + x]
            raw += bytes((r, g, b, a))

    def chunk(t, data):
        c = struct.pack(">I", len(data)) + t + data
        return c + struct.pack(">I", zlib.crc32(t + data) & 0xFFFFFFFF)

    png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 6, 0, 0, 0))
    png += chunk(b"IDAT", zlib.compress(bytes(raw), 9)) + chunk(b"IEND", b"")
    with open(path, "wb") as f:
        f.write(png)


# ===================== Материалы =====================
# Обычный облик и взломанный: (основной цвет, цвет прожилок/узора, светится ли)
PALETTE = {
    "normal": {
        "marble": ((234, 233, 228), (178, 178, 184), False),
        "dark": ((74, 66, 58), (52, 46, 40), False),
        "gold": ((214, 168, 64), (255, 222, 120), False),
        "cyan": ((96, 228, 255), (200, 250, 255), True),
        "steel": ((206, 228, 236), (120, 220, 255), False),
        "cloth": ((228, 226, 218), (196, 192, 182), False),
        "red": ((168, 40, 44), (120, 26, 30), False),
    },
    "shadow": {
        "marble": ((30, 28, 36), (52, 48, 62), False),
        "dark": ((16, 14, 20), (28, 24, 34), False),
        "gold": ((78, 44, 112), (128, 84, 176), False),
        "cyan": ((178, 92, 255), (232, 190, 255), True),
        "steel": ((46, 40, 62), (176, 96, 255), False),
        "cloth": ((24, 22, 30), (40, 36, 50), False),
        "red": ((62, 22, 84), (40, 14, 56), False),
    },
}
SHADE = {"up": 1.10, "down": 0.68, "north": 1.0, "south": 0.84, "east": 0.94, "west": 0.90}


def clamp(v):
    return max(0, min(255, int(v)))


def mul(c, k):
    return (clamp(c[0] * k), clamp(c[1] * k), clamp(c[2] * k))


# ===================== Модель =====================


class Cube:
    def __init__(self, origin, size, mat, pivot=None, rotation=None):
        self.origin, self.size, self.mat = origin, size, mat
        self.pivot, self.rotation = pivot, rotation
        self.uv = None

    def footprint(self):
        w, h, d = (int(math.ceil(s)) for s in self.size)
        return 2 * (w + d), d + h


class Bone:
    def __init__(self, name, parent, pivot, cubes, rotation=None):
        self.name, self.parent, self.pivot, self.cubes, self.rotation = name, parent, pivot, cubes, rotation


def C(o, s, mat="marble", **kw):
    return Cube(list(o), list(s), mat, **kw)


def mirror(cubes):
    """Зеркало по X (левая рука/нога из правой)."""
    out = []
    for c in cubes:
        o = [-(c.origin[0] + c.size[0]), c.origin[1], c.origin[2]]
        piv = None if c.pivot is None else [-c.pivot[0], c.pivot[1], c.pivot[2]]
        rot = None if c.rotation is None else [c.rotation[0], -c.rotation[1], -c.rotation[2]]
        out.append(Cube(o, list(c.size), c.mat, piv, rot))
    return out


def mp(p):
    return [-p[0], p[1], p[2]]


def pack(bones, width):
    """Упаковка развёрток полками: у каждого куба своя область, без пересечений."""
    cubes = [c for b in bones for c in b.cubes]
    order = sorted(cubes, key=lambda c: (-c.footprint()[1], -c.footprint()[0]))
    x = y = shelf = 0
    for c in order:
        fw, fh = c.footprint()
        assert fw <= width, (fw, width)
        if x + fw > width:
            x, y, shelf = 0, y + shelf, 0
        c.uv = [x, y]
        x += fw
        shelf = max(shelf, fh)
    height = y + shelf
    size = 16
    while size < height:
        size *= 2
    return size


def faces(c):
    w, h, d = (int(math.ceil(s)) for s in c.size)
    u, v = c.uv
    return {
        "up": (u + d, v, w, d),
        "down": (u + d + w, v, w, d),
        "west": (u, v + d, d, h),
        "north": (u + d, v + d, w, h),
        "east": (u + d + w, v + d, d, h),
        "south": (u + 2 * d + w, v + d, w, h),
    }


def paint(bones, tw, th, variant, seed):
    rnd = random.Random(seed)
    px = [(0, 0, 0, 0)] * (tw * th)
    glow = [(0, 0, 0, 0)] * (tw * th)
    pal = PALETTE[variant]

    def put(x, y, col, lit=False):
        if 0 <= x < tw and 0 <= y < th:
            px[y * tw + x] = (col[0], col[1], col[2], 255)
            glow[y * tw + x] = (col[0], col[1], col[2], 255) if lit else (0, 0, 0, 0)

    for b in bones:
        for c in b.cubes:
            mats = c.mat.split("+")
            base_name = mats[0]
            base, vein, lit = pal[base_name]
            for face, (fx, fy, fw, fh) in faces(c).items():
                k = SHADE[face]
                for yy in range(fh):
                    for xx in range(fw):
                        n = 1 + (rnd.random() - 0.5) * (0.10 if base_name != "cyan" else 0.05)
                        # Мягкий вертикальный градиент: сверху светлее
                        g = 1.04 - 0.10 * (yy / max(1, fh - 1)) if face not in ("up", "down") else 1.0
                        col = mul(base, k * n * g)
                        put(fx + xx, fy + yy, col, lit)
                # Прожилки мрамора: косые линии
                if base_name in ("marble", "cloth", "red") and fw * fh >= 6:
                    for _ in range(max(1, fw * fh // 28)):
                        sx, sy = rnd.randrange(fw), rnd.randrange(fh)
                        dx = rnd.choice((-1, 1))
                        for t in range(rnd.randint(2, 5)):
                            x, y = sx + dx * t, sy + t // 2 + (t % 2)
                            if 0 <= x < fw and 0 <= y < fh:
                                put(fx + x, fy + y, mul(vein, k * (0.95 + rnd.random() * 0.1)))
                if base_name == "gold":
                    # Блик сверху-слева
                    for xx in range(min(fw, 2)):
                        put(fx + xx, fy, mul(vein, k))
                if base_name == "steel" and face in ("north", "south", "up", "down", "east", "west"):
                    # Светящаяся кромка вдоль длинной стороны
                    if fw >= fh:
                        for xx in range(fw):
                            put(fx + xx, fy + fh - 1, pal["cyan"][0], True)
                    else:
                        for yy in range(fh):
                            put(fx + fw - 1, fy + yy, pal["cyan"][0], True)
                if "gold" in mats[1:] and face not in ("down",) and fw >= 3 and fh >= 3:
                    gc = mul(pal["gold"][0], k)
                    for xx in range(fw):
                        put(fx + xx, fy, gc)
                        put(fx + xx, fy + fh - 1, gc)
                    for yy in range(fh):
                        put(fx, fy + yy, gc)
                        put(fx + fw - 1, fy + yy, gc)
                if "cyan" in mats[1:] and face in ("north", "south", "east", "west") and fw >= 3 and fh >= 3:
                    # «Схема»: горизонталь на трети высоты и отвод вниз
                    cc = pal["cyan"][0]
                    yl = fy + max(1, fh // 3)
                    x0, x1 = fx + 1, fx + fw - 2
                    for xx in range(x0, x1 + 1):
                        put(xx, yl, cc, True)
                    xv = fx + max(1, fw // 4) if rnd.random() < 0.5 else fx + fw - 1 - max(1, fw // 4)
                    for yy in range(yl, fy + fh - 1):
                        put(xv, yy, cc, True)
    return px, glow


def geo_json(name, bones, tw, th, bounds):
    out_bones = []
    for b in bones:
        jb = {"name": b.name, "pivot": b.pivot}
        if b.parent:
            jb["parent"] = b.parent
        if b.rotation:
            jb["rotation"] = b.rotation
        cubes = []
        for c in b.cubes:
            jc = {"origin": c.origin, "size": c.size, "uv": c.uv}
            if c.pivot is not None:
                jc["pivot"] = c.pivot
            if c.rotation is not None:
                jc["rotation"] = c.rotation
            cubes.append(jc)
        if cubes:
            jb["cubes"] = cubes
        out_bones.append(jb)
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.{name}",
                "texture_width": tw, "texture_height": th,
                "visible_bounds_width": bounds[0], "visible_bounds_height": bounds[1],
                "visible_bounds_offset": [0, bounds[1] / 2 - 0.5, 0],
            },
            "bones": out_bones,
        }],
    }


# ===================== Анимации =====================


def kf(frames, easing="easeInOutSine"):
    """{время: вектор} → ключи GeckoLib."""
    out = {}
    for t, v in frames.items():
        e = {"vector": v}
        if easing:
            e["easing"] = easing
        out[f"{t:.2f}" if isinstance(t, float) else f"{t}.0" if isinstance(t, int) else t] = e
    return out


def anim(length, loop, bones):
    a = {"animation_length": length, "bones": {}}
    if loop:
        a["loop"] = True
    for bone, channels in bones.items():
        a["bones"][bone] = {ch: kf(frames) for ch, frames in channels.items()}
    return a


def biped_walk(t=1.0, arm=30, leg=32, bob=0.4, extra=None):
    h = t / 2
    bones = {
        "legR": {"rotation": {0.0: [leg, 0, 0], h: [-leg, 0, 0], t: [leg, 0, 0]}},
        "legL": {"rotation": {0.0: [-leg, 0, 0], h: [leg, 0, 0], t: [-leg, 0, 0]}},
        "armR": {"rotation": {0.0: [-arm, 0, 0], h: [arm, 0, 0], t: [-arm, 0, 0]}},
        "armL": {"rotation": {0.0: [arm, 0, 0], h: [-arm, 0, 0], t: [arm, 0, 0]}},
        "body": {"position": {0.0: [0, 0, 0], t / 4: [0, bob, 0], h: [0, 0, 0], 3 * t / 4: [0, bob, 0], t: [0, 0, 0]}},
    }
    if extra:
        bones.update(extra)
    return anim(t, True, bones)


def biped_idle(t=2.4, extra=None):
    bones = {
        "body": {"position": {0.0: [0, 0, 0], t / 2: [0, -0.3, 0], t: [0, 0, 0]}},
        "head": {"rotation": {0.0: [0, 0, 0], t / 2: [2, 4, 0], t: [0, 0, 0]}},
        "armR": {"rotation": {0.0: [0, 0, 0], t / 2: [-3, 0, 2], t: [0, 0, 0]}},
        "armL": {"rotation": {0.0: [0, 0, 0], t / 2: [-3, 0, -2], t: [0, 0, 0]}},
    }
    if extra:
        bones.update(extra)
    return anim(t, True, bones)


# ===================== Мобы =====================


# ===================== Стиль v2 (контрольная модель — Клинковик) =====================
# Материалы рисуются по-разному: мраморные панели с фаской и сколами, золото с бликом и заклёпками,
# тёмные суставы с рёбрами, энергия с ярким центром, клинок со светящейся кромкой.
# Модификаторы после «+»: trim (золотая окантовка), seam (шов панели), circuit (энергоканал),
# visor (Т-образная прорезь шлема), rivet (заклёпки), vents (решётка), emblem (ромб-эмблема), worn (сколы).
PALETTE2 = {
    "normal": {
        "marble": {"base": (236, 234, 228), "hi": (250, 249, 245), "lo": (196, 194, 190), "vein": (176, 176, 184), "chip": (206, 200, 188)},
        "marble2": {"base": (214, 210, 200), "hi": (228, 225, 216), "lo": (170, 166, 156), "vein": (160, 158, 160), "chip": (186, 180, 168)},
        "gold": {"base": (212, 166, 62), "hi": (255, 224, 124), "lo": (148, 104, 34), "dot": (110, 74, 24)},
        "joint": {"base": (72, 66, 62), "hi": (110, 102, 94), "lo": (40, 36, 34)},
        "energy": {"base": (96, 228, 255), "hi": (214, 252, 255), "lo": (40, 150, 196)},
        "blade": {"base": (176, 236, 248), "hi": (232, 255, 255), "lo": (110, 196, 220)},
        "line": (96, 228, 255), "line_hi": (210, 252, 255), "groove": (118, 116, 120), "void": (22, 26, 34),
    },
    "shadow": {
        "marble": {"base": (34, 32, 42), "hi": (54, 50, 66), "lo": (20, 18, 26), "vein": (60, 52, 78), "chip": (46, 40, 58)},
        "marble2": {"base": (52, 36, 74), "hi": (68, 48, 94), "lo": (34, 22, 50), "vein": (80, 58, 108), "chip": (44, 30, 62)},
        "gold": {"base": (80, 46, 116), "hi": (132, 88, 182), "lo": (50, 26, 74), "dot": (30, 16, 44)},
        "joint": {"base": (24, 20, 30), "hi": (44, 38, 56), "lo": (12, 10, 16)},
        "energy": {"base": (168, 88, 246), "hi": (226, 186, 255), "lo": (98, 44, 156)},
        "blade": {"base": (62, 40, 96), "hi": (110, 72, 160), "lo": (36, 22, 56)},
        "line": (168, 88, 246), "line_hi": (222, 180, 255), "groove": (14, 12, 18), "void": (8, 6, 12),
    },
}
SIDES = ("north", "south", "east", "west")


def paint2(bones, tw, th, variant, seed):
    rnd = random.Random(seed)
    px = [(0, 0, 0, 0)] * (tw * th)
    glow = [(0, 0, 0, 0)] * (tw * th)
    pal = PALETTE2[variant]
    # Теневой облик: свечение умеренное — светятся только линии и центр ядра, без ореола
    shadow = variant == "shadow"

    def put(x, y, col, lit=False):
        if 0 <= x < tw and 0 <= y < th:
            px[y * tw + x] = (col[0], col[1], col[2], 255)
            glow[y * tw + x] = (col[0], col[1], col[2], 255) if lit else (0, 0, 0, 0)

    for b in bones:
        for c in b.cubes:
            mats = c.mat.split("+")
            name, mods = mats[0], set(mats[1:])
            m = pal[name]
            for face, (fx, fy, fw, fh) in faces(c).items():
                k = SHADE[face]
                side = face in SIDES
                at = lambda x, y, col, lit=False: put(fx + x, fy + y, mul(col, k) if not lit else col, lit)
                # --- основа материала ---
                for y in range(fh):
                    for x in range(fw):
                        if name in ("marble", "marble2"):
                            # Плита с фаской: светлая верхняя кромка, тень снизу и справа
                            n = 1 + (rnd.random() - 0.5) * 0.04
                            col = mul(m["base"], n)
                            if side and y == 0 and fh > 2:
                                col = m["hi"]
                            elif side and (y == fh - 1 or x == fw - 1) and fh > 2 and fw > 2:
                                col = mul(m["lo"], 1.08)
                            at(x, y, col)
                        elif name == "gold":
                            # Чеканная пластина: горизонтальная «шлифовка», блик сверху, тень снизу
                            col = mul(m["base"], 1.04 if y % 2 == 0 else 0.97)
                            if y == 0 or (not side and x == 0):
                                col = m["hi"]
                            elif y == fh - 1 and fh > 1:
                                col = m["lo"]
                            at(x, y, col)
                        elif name == "joint":
                            # Сустав: тёмный металл с рёбрами через строку
                            col = m["hi"] if (y % 2 == 0 and side) else m["base"]
                            if x == 0 or x == fw - 1:
                                col = m["lo"]
                            at(x, y, col)
                        elif name == "energy":
                            # Ядро: яркий центр, тёмная кайма
                            cx, cy = (fw - 1) / 2, (fh - 1) / 2
                            d = max(abs(x - cx) / max(1, cx + 0.5), abs(y - cy) / max(1, cy + 0.5))
                            col = m["hi"] if d < 0.45 else m["base"] if d < 0.9 else m["lo"]
                            at(x, y, col, lit=not shadow or d < 0.9)
                        elif name == "blade":
                            # Кристаллический клинок: светлый дол по середине плоскости, тёмные грани
                            t = y / max(1, fh - 1) if face in ("east", "west") else x / max(1, fw - 1)
                            col = m["hi"] if abs(t - 0.5) < 0.2 else m["base"] if abs(t - 0.5) < 0.45 else m["lo"]
                            at(x, y, col)
                # --- прожилки и сколы мрамора ---
                if name in ("marble", "marble2") and fw * fh >= 9:
                    for _ in range(max(1, fw * fh // 45)):
                        sx, sy = rnd.randrange(fw), rnd.randrange(fh)
                        dx = rnd.choice((-1, 1))
                        for t in range(rnd.randint(3, 6)):
                            x, y = sx + dx * (t // 2), sy + t
                            if 0 <= x < fw and 1 <= y < fh - 1:
                                at(x, y, m["vein"])
                    chips = fw * fh // (14 if "worn" in mods else 30)
                    for _ in range(chips):
                        # Скол — у кромки: тёмная точка и светлая под ней
                        edge = rnd.choice(("t", "b", "l", "r"))
                        x = rnd.randrange(fw) if edge in "tb" else (0 if edge == "l" else fw - 1)
                        y = rnd.randrange(fh) if edge in "lr" else (0 if edge == "t" else fh - 1)
                        at(x, y, m["chip"])
                        if 0 <= y + 1 < fh and edge == "t":
                            at(x, y + 1, m["lo"])
                # --- клинок: светятся лезвия (длинные узкие грани) и остриё ---
                if name == "blade" and (face in ("up", "down", "north") or fw == 1 or fh == 1):
                    for y in range(fh):
                        for x in range(fw):
                            at(x, y, pal["line"] if shadow else pal["line_hi"], True)
                # --- модификаторы ---
                big = fw >= 3 and fh >= 3
                if "trim" in mods and big and face != "down":
                    g = pal["gold"]
                    if fw >= 6 and fh >= 5 or not side:
                        # Крупная грань: золотая рамка с внутренней тенью
                        for x in range(fw):
                            at(x, 0, g["hi"])
                            at(x, fh - 1, g["lo"])
                        for y in range(1, fh - 1):
                            at(0, y, g["base"])
                            at(fw - 1, y, g["lo"])
                        if fw >= 5 and fh >= 5:
                            for x in range(1, fw - 1):
                                at(x, 1, m["lo"] if name in ("marble", "marble2") else g["lo"])
                    else:
                        # Мелкая грань: только золотой обод сверху и тёмный шов снизу
                        for x in range(fw):
                            at(x, 0, g["hi"])
                            at(x, fh - 1, pal["groove"])
                if "seam" in mods and side and fw >= 4 and fh >= 3:
                    sx = fw // 2
                    for y in range(fh):
                        at(sx, y, pal["groove"])
                    if fh >= 4:
                        at(sx - 1, 1, pal["gold"]["base"])
                        at(sx + 1, fh - 2, pal["gold"]["base"])
                if "circuit" in mods and side and fw >= 3 and fh >= 4:
                    # Канал: вертикаль по центру грани в тёмной канавке, узел на 2/3 высоты
                    cx, ny = fw // 2, max(2, fh * 2 // 3)
                    for y in range(1, fh - 1):
                        if cx - 1 >= 0:
                            at(cx - 1, y, pal["groove"])
                        if cx + 1 < fw:
                            at(cx + 1, y, pal["groove"])
                    for y in range(1, fh - 1):
                        at(cx, y, pal["line"], True)
                    for ox in (-1, 1):
                        if 0 <= cx + ox < fw:
                            at(cx + ox, ny, pal["line"], True)
                    at(cx, ny, pal["line_hi"], True)
                if "visor" in mods and face == "north":
                    yv = fh // 2 - 1
                    for x in range(fw):
                        at(x, yv - 1, pal["void"])
                        at(x, yv + 1, pal["void"])
                    for x in range(1, fw - 1):
                        at(x, yv, pal["line"], True)
                    cx = fw // 2
                    for y in range(yv + 1, fh - 1):
                        at(cx - 1, y, pal["void"])
                        at(cx, y, pal["line"], True)
                    at(cx - 1, yv, pal["line_hi"], True)
                    at(cx, yv, pal["line_hi"], True)
                if "rivet" in mods and face != "down" and fw >= 4 and fh >= 3:
                    g = pal["gold"]
                    for x, y in ((1, 1), (fw - 2, 1), (1, fh - 2), (fw - 2, fh - 2)):
                        at(x, y, g["dot"] if "dot" in g else pal["groove"])
                if "vents" in mods and side and fw >= 3 and fh >= 4:
                    for y in range(1, fh - 1, 2):
                        for x in range(1, fw - 1):
                            at(x, y, pal["void"])
                        at(fw // 2, y, pal["line"], True)
                if "sun" in mods and face == "north" and fw >= 5 and fh >= 5:
                    g = pal["gold"]
                    cx, cy = fw // 2, fh // 2
                    for y in range(fh):
                        for x in range(fw):
                            dx, dy = x - cx, y - cy
                            if dx == 0 or dy == 0 or abs(dx) == abs(dy):
                                at(x, y, g["hi"])
                            else:
                                at(x, y, g["lo"])
                    at(cx, cy, g["base"])
                if "emblem" in mods and side and fw >= 5 and fh >= 5:
                    cx, cy = fw // 2, fh // 2
                    r = min(fw, fh) // 2 - 1
                    for y in range(fh):
                        for x in range(fw):
                            d = abs(x - cx) + abs(y - cy)
                            if d == r:
                                at(x, y, pal["gold"]["hi"])
                            elif d < r - 1:
                                at(x, y, pal["line"], True)
                            elif d == r - 1:
                                at(x, y, pal["void"])
                    at(cx, cy, pal["line_hi"], True)
    return px, glow


def check_uv(bones, tw, th):
    """Области развёртки не пересекаются и лежат внутри текстуры."""
    used = set()
    for b in bones:
        for c in b.cubes:
            fw, fh = c.footprint()
            u, v = c.uv
            assert u + fw <= tw and v + fh <= th, (b.name, c.origin)
            for face, (x0, y0, w, h) in faces(c).items():
                for y in range(y0, y0 + h):
                    for x in range(x0, x0 + w):
                        assert (x, y) not in used, (b.name, c.origin, face)
                        used.add((x, y))


def klinkovik():
    """
    Клинковик — рядовой ближнего боя, контрольная модель стиля Цитадели (референс docs/refs/klinkovik.jpg).
    Силуэт: высокий шлем с Т-визором и золотым гребнем, широкие наплечники с окантовкой,
    клиновидная грудь с золотым солнцем, узкая талия с открытым суставом, длинный кристаллический
    меч в правой руке. Суставы — золотые диски (плечи, локти, колени). Рост 2,3 блока (37 px).
    """
    shoulder = [
        C([-9.5, 25, -1.5], [3, 3, 3], "gold+rivet"),        # плечевой диск
        C([-12, 27, -3.5], [6, 4, 7], "marble+trim"),         # наплечник
        C([-12.5, 24, -3], [2, 3, 6], "marble+worn"),         # нижняя пластина наплечника
    ]
    arm = [
        C([-9, 20.5, -1.5], [3, 4, 3], "marble+circuit"),    # плечо
        C([-9.5, 18.5, -2], [4, 2, 4], "gold"),              # локоть
        C([-10, 15, -2.5], [5, 4, 5], "marble+trim+circuit"),  # наручь
        C([-9.5, 13, -2], [4, 2, 4], "joint"),               # кулак
    ]
    leg = [
        C([-5, 10.5, -2], [3, 6, 4], "marble+circuit"),      # бедро
        C([-5, 9.5, -1.5], [3, 1, 3], "joint"),              # колено
    ]
    shin = [
        C([-5.5, 8, -3], [3, 3, 1], "gold+rivet"),            # коленный диск
        C([-6, 3, -2.5], [5, 6, 5], "marble+trim+circuit"),   # поножь — шире бедра
        C([-5, 2, -1.5], [3, 1, 3], "joint"),                 # лодыжка
        C([-6, 0, -3.5], [5, 2, 6], "marble+trim"),           # стопа
        C([-5, 0, -5], [3, 1, 2], "gold"),                    # носок
    ]
    bones = [
        Bone("body", None, [0, 16, 0], [
            C([-4, 14, -2.5], [8, 3, 5], "marble+trim"),      # таз
            C([-1.5, 10.5, -3.5], [3, 5, 1], "marble+trim"),  # передняя пластина
            C([-2.5, 17, -1.5], [5, 4, 3], "joint+vents"),    # открытый позвоночный сустав
            C([-4.5, 21, -2.5], [9, 3, 5], "marble+circuit"), # низ груди
            C([-5.5, 24, -3], [11, 6, 6], "marble+trim"),     # грудь
            C([-3, 30, -2.5], [6, 1, 5], "gold"),             # воротник
            C([-3.5, 22, 3], [7, 7, 1], "joint+vents"),       # спинной радиатор
        ]),
        Bone("core", "body", [0, 26.5, -3], [
            C([-2.5, 24.5, -3.5], [5, 5, 1], "gold+sun"),     # золотое солнце
            C([-0.5, 26.5, -4], [1, 1, 1], "energy"),         # искра в центре
        ]),
        Bone("head", "body", [0, 30, 0], [
            C([-1.5, 29.5, -1.5], [3, 2, 3], "joint"),        # шея
            C([-3, 31, -3.5], [6, 7, 6], "marble+visor"),     # высокий шлем
            C([-0.5, 34.5, -4], [1, 3.5, 1], "gold"),         # гребень над визором
            C([-0.5, 38, -3.5], [1, 1, 7], "gold"),           # гребень по темени, за шлем
            C([-3.5, 32, -2], [1, 3, 3], "gold"),             # височные диски
            C([2.5, 32, -2], [1, 3, 3], "gold"),
        ]),
        Bone("armR", "body", [-7.5, 26.5, 0], shoulder + arm),
        # Меч: рукоять в кулаке, клинок вперёд и вниз (наклон костью)
        Bone("weapon", "armR", [-7.5, 14, 0], [
            C([-8, 13.5, 2], [1, 1, 1], "gold"),              # навершие
            C([-8.5, 11.5, -3], [2, 5, 1], "gold"),           # гарда
            C([-8, 13.5, -3.5], [1, 1, 1], "energy"),         # камень гарды
            C([-8, 12.5, -17], [1, 2, 14], "blade"),          # клинок
            C([-8, 13, -19], [1, 1, 2], "blade"),             # остриё
        ], rotation=[40, 0, 0]),
        Bone("armL", "body", [7.5, 26.5, 0], mirror(shoulder) + mirror(arm)),
        Bone("legR", "body", [-3.5, 16, 0], leg),
        Bone("shinR", "legR", [-3.5, 10, 0], shin),
        Bone("legL", "body", [3.5, 16, 0], mirror(leg)),
        Bone("shinL", "legL", [3.5, 10, 0], mirror(shin)),
    ]
    t = 1.0
    walk = anim(t, True, {
        "legR": {"rotation": {0.0: [26, 0, 0], 0.5: [-26, 0, 0], 1.0: [26, 0, 0]}},
        "legL": {"rotation": {0.0: [-26, 0, 0], 0.5: [26, 0, 0], 1.0: [-26, 0, 0]}},
        # Колено сгибается, пока нога идёт вперёд
        "shinR": {"rotation": {0.0: [0, 0, 0], 0.25: [38, 0, 0], 0.5: [4, 0, 0], 1.0: [0, 0, 0]}},
        "shinL": {"rotation": {0.0: [4, 0, 0], 0.5: [0, 0, 0], 0.75: [38, 0, 0], 1.0: [4, 0, 0]}},
        # Рука с клинком качается меньше: клинок длинный
        "armR": {"rotation": {0.0: [-16, 0, 4], 0.5: [14, 0, 4], 1.0: [-16, 0, 4]}},
        "armL": {"rotation": {0.0: [22, 0, -4], 0.5: [-22, 0, -4], 1.0: [22, 0, -4]}},
        "body": {"position": {0.0: [0, 0, 0], 0.25: [0, 0.6, 0], 0.5: [0, 0, 0], 0.75: [0, 0.6, 0], 1.0: [0, 0, 0]},
                 "rotation": {0.0: [3, -4, 0], 0.5: [3, 4, 0], 1.0: [3, -4, 0]}},
        "head": {"rotation": {0.0: [-3, 4, 0], 0.5: [-3, -4, 0], 1.0: [-3, 4, 0]}},
    })
    anims = {
        "idle": anim(2.4, True, {
            "body": {"position": {0.0: [0, 0, 0], 1.2: [0, -0.3, 0], 2.4: [0, 0, 0]}},
            "head": {"rotation": {0.0: [0, 0, 0], 1.2: [2, 5, 0], 2.4: [0, 0, 0]}},
            "armR": {"rotation": {0.0: [-4, 0, 5], 1.2: [-7, 0, 7], 2.4: [-4, 0, 5]}},
            "armL": {"rotation": {0.0: [-4, 0, -4], 1.2: [-6, 0, -6], 2.4: [-4, 0, -4]}},
            "weapon": {"rotation": {0.0: [0, 0, 0], 1.2: [3, 0, 0], 2.4: [0, 0, 0]}},
        }),
        "walk": walk,
        # Удар клинком сверху: замах над плечом (0,15 с), рубка к 0,25 с — совпадает с уроном (5 тиков)
        "attack": anim(0.6, False, {
            "armR": {"rotation": {0.0: [0, 0, 0], 0.14: [-160, 0, 18], 0.26: [-30, 0, 8], 0.4: [-22, 0, 6], 0.6: [0, 0, 0]}},
            "body": {"rotation": {0.0: [0, 0, 0], 0.14: [-6, -16, 0], 0.26: [10, 18, 0], 0.6: [0, 0, 0]}},
            "armL": {"rotation": {0.0: [0, 0, 0], 0.14: [-20, 0, -10], 0.26: [10, 0, -6], 0.6: [0, 0, 0]}},
            "legR": {"rotation": {0.14: [6, 0, 0], 0.26: [-14, 0, 0], 0.6: [0, 0, 0]}},
            "legL": {"rotation": {0.14: [-6, 0, 0], 0.26: [12, 0, 0], 0.6: [0, 0, 0]}},
        }),
        # Строй: меч выставлен вперёд, левая рука у груди, шаг вперёд левой
        "guard": anim(1.2, True, {
            "armR": {"rotation": {0.0: [-44, 10, 0], 0.6: [-46, 10, 0], 1.2: [-44, 10, 0]}},
            "armL": {"rotation": {0.0: [-40, -24, 0], 0.6: [-42, -24, 0], 1.2: [-40, -24, 0]}},
            "body": {"rotation": {0.0: [6, 8, 0], 1.2: [6, 8, 0]}},
            "legR": {"rotation": {0.0: [10, 0, 0], 1.2: [10, 0, 0]}},
            "legL": {"rotation": {0.0: [-12, 0, 0], 1.2: [-12, 0, 0]}},
            "shinL": {"rotation": {0.0: [12, 0, 0], 1.2: [12, 0, 0]}},
        }),
        # Получение урона: короткий откат корпуса назад
        "hurt": anim(0.3, False, {
            "body": {"rotation": {0.0: [0, 0, 0], 0.08: [-10, 0, 3], 0.3: [0, 0, 0]}},
            "head": {"rotation": {0.0: [0, 0, 0], 0.08: [-12, 0, 0], 0.3: [0, 0, 0]}},
            "armR": {"rotation": {0.0: [0, 0, 0], 0.08: [-12, 0, 10], 0.3: [0, 0, 0]}},
            "armL": {"rotation": {0.0: [0, 0, 0], 0.08: [-12, 0, -10], 0.3: [0, 0, 0]}},
        }),
        # Смерть (20 тиков): колени подламываются, корпус оседает и клонится вперёд, клинок опускается
        "death": anim(1.0, False, {
            "body": {"position": {0.0: [0, 0, 0], 0.4: [0, -5.5, 0], 1.0: [0, -7.5, 0]},
                     "rotation": {0.0: [0, 0, 0], 0.4: [14, 0, 0], 1.0: [38, 0, 6]}},
            "legR": {"rotation": {0.0: [0, 0, 0], 0.4: [-52, 0, 0], 1.0: [-52, 0, 0]}},
            "legL": {"rotation": {0.0: [0, 0, 0], 0.4: [-48, 0, 0], 1.0: [-48, 0, 0]}},
            "shinR": {"rotation": {0.0: [0, 0, 0], 0.4: [92, 0, 0], 1.0: [92, 0, 0]}},
            "shinL": {"rotation": {0.0: [0, 0, 0], 0.4: [88, 0, 0], 1.0: [88, 0, 0]}},
            "head": {"rotation": {0.0: [0, 0, 0], 0.5: [26, 0, 0], 1.0: [34, 0, -8]}},
            "armR": {"rotation": {0.0: [0, 0, 0], 0.4: [-18, 0, 10], 1.0: [-28, 0, 16]}},
            "armL": {"rotation": {0.0: [0, 0, 0], 0.4: [-14, 0, -10], 1.0: [-30, 0, -14]}},
            "weapon": {"rotation": {0.0: [0, 0, 0], 0.5: [20, 0, 0], 1.0: [30, 0, 0]}},
        }),
    }
    return "klinkovik", bones, anims, (2.0, 2.6), 128


def topornik():
    arm_r = [
        C([-11, 20, -4], [6, 6, 8], "marble+gold"),
        C([-10, 15, -2], [4, 5, 4]),
        C([-10, 13, -2], [4, 2, 4], "gold"),
        C([-10.5, 8, -2.5], [5, 5, 5], "marble+gold"),
        C([-10, 6, -2], [4, 2, 4], "dark"),
    ]
    leg_r = [
        C([-4.5, 6, -2.5], [4, 5, 5]),
        C([-4, 5, -2], [3, 1, 4], "dark"),
        C([-4.5, 4, -3], [4, 2, 1], "gold"),
        C([-4.5, 1, -2.5], [4, 4, 5], "marble+cyan"),
        C([-5, 0, -3.5], [5, 1, 6], "gold"),
    ]
    bones = [
        Bone("body", None, [0, 12, 0], [
            C([-5, 11, -3], [10, 3, 6]),
            C([-4, 14, -2.5], [8, 2, 5], "dark"),
            C([-5, 15, -3], [10, 1, 6], "cyan"),
            C([-6, 16, -3.5], [12, 9, 7], "marble+cyan"),
            C([-2, 19, -4.5], [4, 4, 1], "gold"),
        ]),
        Bone("head", "body", [0, 25, 0], [
            C([-3, 25, -3], [6, 7, 6]),
            C([-2, 28, -4], [4, 2, 1], "cyan"),
            C([-1, 32, -2], [2, 3, 5]),
            C([-3.5, 25, -3.5], [7, 1, 7], "gold"),
        ]),
        Bone("armR", "body", [-6, 23, 0], arm_r),
        Bone("weapon", "armR", [-8, 7, 0], [
            C([-8.5, 6.5, -16], [1, 1, 20], "gold"),
            C([-9, 2, -18], [2, 10, 5], "steel"),
            C([-9, 6, -19], [2, 2, 1], "gold"),
        ]),
        Bone("armL", "body", mp([-6, 23, 0]), mirror(arm_r)),
        Bone("legR", "body", [-2.5, 11, 0], leg_r),
        Bone("legL", "body", mp([-2.5, 11, 0]), mirror(leg_r)),
    ]
    anims = {
        "idle": biped_idle(2.8),
        "walk": biped_walk(1.3, arm=18, leg=26, bob=0.6),
        # Широкий замах по дуге: от левого плеча вправо
        "attack": anim(0.9, False, {
            "armR": {"rotation": {0.0: [0, 0, 0], 0.35: [-80, -70, 0], 0.6: [-70, 80, 0], 0.9: [0, 0, 0]}},
            "body": {"rotation": {0.0: [0, 0, 0], 0.35: [0, 35, 0], 0.6: [0, -40, 0], 0.9: [0, 0, 0]}},
            "legR": {"rotation": {0.35: [-10, 0, 0], 0.6: [10, 0, 0], 0.9: [0, 0, 0]}},
        }),
    }
    return "topornik", bones, anims, (2.0, 2.6), 128


def snayper():
    arm_r = [
        C([-7, 26, -2], [3, 3, 4], "marble+gold"),
        C([-6.5, 21, -1], [2, 5, 2]),
        C([-6.5, 20, -1], [2, 1, 2], "gold"),
        C([-7, 15, -1.5], [3, 5, 3], "marble+cyan"),
        C([-6.5, 13, -1], [2, 2, 2], "dark"),
    ]
    leg_r = [
        C([-3, 8, -1.5], [3, 6, 3]),
        C([-2.5, 7, -1], [2, 1, 2], "dark"),
        C([-3, 6, -2], [3, 2, 1], "gold"),
        C([-3, 1, -1.5], [3, 6, 3], "marble+cyan"),
        C([-3.5, 0, -2.5], [4, 1, 4], "gold"),
    ]
    bones = [
        Bone("body", None, [0, 15, 0], [
            C([-3, 14, -2], [6, 3, 4]),
            C([-2, 17, -1.5], [4, 3, 3], "dark"),
            C([-4, 20, -2.5], [8, 9, 5], "marble+cyan"),
            C([-1, 24, -3], [2, 2, 1], "gold"),
            C([-3, 29, -2], [6, 1, 4], "gold"),
        ]),
        Bone("cape", "body", [0, 29, 2.5], [C([-4, 9, 2.5], [8, 20, 1], "cloth+gold")]),
        Bone("head", "body", [0, 30, 0], [
            C([-2.5, 30, -3], [5, 6, 5]),
            C([-2, 31, -3.5], [4, 4, 1], "gold"),
            C([-1, 32, -4], [2, 2, 1], "cyan"),
        ]),
        Bone("armR", "body", [-5, 28, 0], arm_r),
        Bone("weapon", "armR", [-5.5, 14, 0], [
            C([-6.5, 13.5, -9], [2, 2, 10]),
            C([-11, 14, -9], [11, 1, 1], "gold"),
            C([-6, 15.5, -11], [1, 1, 4], "cyan"),
        ]),
        Bone("armL", "body", mp([-5, 28, 0]), mirror(arm_r)),
        Bone("legR", "body", [-1.5, 14, 0], leg_r),
        Bone("legL", "body", mp([-1.5, 14, 0]), mirror(leg_r)),
    ]
    aim = {
        "armR": {"rotation": {0.0: [-90, 0, 0], 1.0: [-90, 0, 0]}},
        "armL": {"rotation": {0.0: [-80, 35, 0], 1.0: [-80, 35, 0]}},
        "head": {"rotation": {0.0: [0, 0, 0], 1.0: [0, 0, 0]}},
        # На колено
        "body": {"position": {0.0: [0, -4, 0], 1.0: [0, -4, 0]}},
        "legR": {"rotation": {0.0: [-90, 0, 0], 1.0: [-90, 0, 0]}},
        "legL": {"rotation": {0.0: [20, 0, 0], 1.0: [20, 0, 0]}},
        "cape": {"rotation": {0.0: [12, 0, 0], 1.0: [12, 0, 0]}},
    }
    anims = {
        "idle": biped_idle(3.0, extra={"cape": {"rotation": {0.0: [4, 0, 0], 1.5: [8, 0, 0], 3.0: [4, 0, 0]}}}),
        "walk": biped_walk(1.1, arm=22, leg=28, extra={"cape": {"rotation": {0.0: [14, 0, 0], 0.55: [20, 0, 0], 1.1: [14, 0, 0]}}}),
        "aim": anim(1.0, True, aim),
        "shoot": anim(0.4, False, {
            "armR": {"rotation": {0.0: [-90, 0, 0], 0.08: [-110, 0, 0], 0.4: [-90, 0, 0]}},
            "armL": {"rotation": {0.0: [-80, 35, 0], 0.4: [-80, 35, 0]}},
            "body": {"position": {0.0: [0, -4, 0], 0.4: [0, -4, 0]}},
            "legR": {"rotation": {0.0: [-90, 0, 0], 0.4: [-90, 0, 0]}},
            "legL": {"rotation": {0.0: [20, 0, 0], 0.4: [20, 0, 0]}},
        }),
        "attack": anim(0.4, False, {
            "armR": {"rotation": {0.0: [0, 0, 0], 0.15: [-70, 0, 0], 0.4: [0, 0, 0]}},
        }),
    }
    return "snayper", bones, anims, (1.4, 2.8), 128


def remontny():
    arm_r = [
        C([-11, 17, -3], [4, 5, 6], "marble+gold"),
        C([-10.5, 10, -2], [3, 7, 4]),
        C([-11, 7, -2.5], [4, 3, 5], "gold"),
    ]
    tool_hi = [C([-15, 19, -4], [9, 1, 1], "steel"), C([-17, 18, -5], [2, 3, 3], "gold"), C([-18, 19, -4], [1, 1, 1], "cyan")]
    tool_lo = [C([-15, 13, -4], [9, 1, 1], "steel"), C([-17, 12, -5], [2, 3, 3], "gold"), C([-18, 12, -4], [1, 1, 1], "gold")]
    leg_r = [
        C([-5.5, 2, -2], [4, 6, 4], "marble+gold"),
        C([-5, 5, -2.5], [3, 2, 1], "gold"),
        C([-6, 0, -3], [5, 2, 6]),
    ]
    bones = [
        Bone("body", None, [0, 10, 0], [
            C([-7, 9, -6], [14, 14, 12], "marble+cyan"),
            C([-6, 7, -5], [12, 2, 10]),
            C([-6, 23, -5], [12, 2, 10]),
            C([-7.5, 15, -6.5], [15, 1, 13], "gold"),
        ]),
        Bone("head", "body", [0, 25, 0], [
            C([-4, 25, -4], [8, 4, 8]),
            C([-1, 26, -5], [2, 2, 1], "cyan"),
        ]),
        Bone("core", "body", [0, 16, -7], [
            C([-3, 13, -7], [6, 6, 1], "gold"),
            C([-2, 14, -8], [4, 4, 1], "cyan"),
        ]),
        Bone("armR", "body", [-7, 20, 0], arm_r),
        Bone("armL", "body", mp([-7, 20, 0]), mirror(arm_r)),
        Bone("toolR1", "body", [-6, 19.5, -3.5], tool_hi),
        Bone("toolR2", "body", [-6, 13.5, -3.5], tool_lo),
        Bone("toolL1", "body", mp([-6, 19.5, -3.5]), mirror(tool_hi)),
        Bone("toolL2", "body", mp([-6, 13.5, -3.5]), mirror(tool_lo)),
        Bone("orbit", "body", [0, 16, 0], [
            C([-1.5, 15, -14], [3, 4, 1], "marble+gold"),
            C([-1.5, 15, 13], [3, 4, 1], "marble+gold"),
            C([13, 15, -1.5], [1, 4, 3], "marble+gold"),
            C([-14, 15, -1.5], [1, 4, 3], "marble+gold"),
        ]),
        Bone("legR", "body", [-3.5, 8, 0], leg_r),
        Bone("legL", "body", mp([-3.5, 8, 0]), mirror(leg_r)),
    ]
    spin = {"orbit": {"rotation": {0.0: [0, 0, 0], 4.0: [0, 360, 0]}}}
    tools_idle = {
        "toolR1": {"rotation": {0.0: [0, 0, 0], 2.0: [0, 10, 8], 4.0: [0, 0, 0]}},
        "toolL2": {"rotation": {0.0: [0, 0, 0], 2.0: [0, -8, -6], 4.0: [0, 0, 0]}},
    }
    idle = {"body": {"position": {0.0: [0, 0, 0], 2.0: [0, -0.4, 0], 4.0: [0, 0, 0]}}}
    idle.update(spin)
    idle.update(tools_idle)
    walk = {
        "legR": {"rotation": {0.0: [20, 0, 0], 0.7: [-20, 0, 0], 1.4: [20, 0, 0]}},
        "legL": {"rotation": {0.0: [-20, 0, 0], 0.7: [20, 0, 0], 1.4: [-20, 0, 0]}},
        "body": {"rotation": {0.0: [0, 0, 3], 0.7: [0, 0, -3], 1.4: [0, 0, 3]}},
        "orbit": {"rotation": {0.0: [0, 0, 0], 1.4: [0, 126, 0]}},
    }
    # Четыре руки бьют быстро по очереди
    jab = {}
    for i, b in enumerate(("toolR1", "toolL1", "toolR2", "toolL2")):
        t0 = i * 0.1
        sign = 1 if b.startswith("toolR") else -1
        jab[b] = {"rotation": {0.0: [0, 0, 0], round(t0 + 0.05, 2): [0, sign * -60, 0], round(t0 + 0.15, 2): [0, 0, 0], 0.6: [0, 0, 0]}}
    charge = {
        "core": {"scale": {0.0: [1, 1, 1], 0.25: [1.35, 1.35, 1.35], 0.5: [1, 1, 1]}},
        "armR": {"rotation": {0.0: [-40, 0, 20], 0.5: [-40, 0, 20]}},
        "armL": {"rotation": {0.0: [-40, 0, -20], 0.5: [-40, 0, -20]}},
        "orbit": {"rotation": {0.0: [0, 0, 0], 0.5: [0, 180, 0]}},
    }
    wave = {
        "body": {"position": {0.0: [0, 0, 0], 0.2: [0, -2, 0], 0.6: [0, 0, 0]}},
        "core": {"scale": {0.0: [1.4, 1.4, 1.4], 0.2: [2.0, 2.0, 2.0], 0.6: [1, 1, 1]}},
        "orbit": {"scale": {0.0: [1, 1, 1], 0.2: [1.6, 1, 1.6], 0.6: [1, 1, 1]}},
    }
    anims = {"idle": anim(4.0, True, idle), "walk": anim(1.4, True, walk), "attack": anim(0.6, False, jab),
             "charge": anim(0.5, True, charge), "wave": anim(0.6, False, wave)}
    return "remontny_avtomat", bones, anims, (2.4, 2.4), 128


def taran():
    leg = lambda z: [C([-11, 5, z - 2], [5, 6, 5], "marble+gold"), C([-11, 1, z - 2], [5, 4, 5]), C([-12, 0, z - 3], [7, 1, 7], "gold")]
    bones = [
        Bone("body", None, [0, 10, 0], [
            C([-9, 9, -8], [18, 11, 18], "marble+cyan"),
            C([-7, 20, -6], [14, 2, 14], "marble+gold"),
            C([-10, 12, -5], [1, 8, 10], "gold"),
            C([9, 12, -5], [1, 8, 10], "gold"),
            C([-4, 13, 10], [8, 5, 1], "dark"),
        ]),
        Bone("head", "body", [0, 16, -8], [
            C([-4, 13, -12], [8, 6, 4]),
            C([-3, 15, -13], [6, 1, 1], "cyan"),
        ]),
        Bone("ram", "body", [0, 11, -8], [
            C([-6, 10, -16], [2, 2, 8], "gold"),
            C([4, 10, -16], [2, 2, 8], "gold"),
            C([-1, 11, -16], [2, 1, 8], "cyan"),
            C([-7, 5, -23], [14, 11, 7], "marble+gold"),
            C([-2, 8, -24], [4, 4, 1], "gold"),
        ]),
        Bone("legFR", "body", [-8.5, 10, -5], leg(-5)),
        Bone("legFL", "body", mp([-8.5, 10, -5]), mirror(leg(-5))),
        Bone("legBR", "body", [-8.5, 10, 6], leg(6)),
        Bone("legBL", "body", mp([-8.5, 10, 6]), mirror(leg(6))),
    ]

    def gait(t, a):
        h = t / 2
        return {
            "legFR": {"rotation": {0.0: [a, 0, 0], h: [-a, 0, 0], t: [a, 0, 0]}},
            "legBL": {"rotation": {0.0: [a, 0, 0], h: [-a, 0, 0], t: [a, 0, 0]}},
            "legFL": {"rotation": {0.0: [-a, 0, 0], h: [a, 0, 0], t: [-a, 0, 0]}},
            "legBR": {"rotation": {0.0: [-a, 0, 0], h: [a, 0, 0], t: [-a, 0, 0]}},
        }

    walk = gait(1.2, 18)
    walk["body"] = {"position": {0.0: [0, 0, 0], 0.3: [0, 0.4, 0], 0.6: [0, 0, 0], 0.9: [0, 0.4, 0], 1.2: [0, 0, 0]}}
    charge = gait(0.4, 35)
    charge["body"] = {"rotation": {0.0: [8, 0, 0], 0.4: [8, 0, 0]}}
    charge["ram"] = {"position": {0.0: [0, 0, -2], 0.4: [0, 0, -2]}}
    anims = {
        "idle": anim(3.0, True, {"body": {"position": {0.0: [0, 0, 0], 1.5: [0, -0.3, 0], 3.0: [0, 0, 0]}},
                                 "ram": {"position": {0.0: [0, 0, 0], 1.5: [0, 0, 0.5], 3.0: [0, 0, 0]}}}),
        "walk": anim(1.2, True, walk),
        "charge": anim(0.4, True, charge),
        # Удар по земле: таран вверх и с силой вниз
        "slam": anim(0.9, False, {
            "ram": {"rotation": {0.0: [0, 0, 0], 0.4: [-50, 0, 0], 0.55: [25, 0, 0], 0.9: [0, 0, 0]},
                    "position": {0.4: [0, 2, 0], 0.55: [0, -3, -3], 0.9: [0, 0, 0]}},
            "body": {"rotation": {0.0: [0, 0, 0], 0.4: [-10, 0, 0], 0.55: [10, 0, 0], 0.9: [0, 0, 0]}},
        }),
        "attack": anim(0.6, False, {
            "ram": {"position": {0.0: [0, 0, 0], 0.15: [0, 0, 2], 0.3: [0, 0, -5], 0.6: [0, 0, 0]}},
        }),
        # Оглушён после удара о стену
        "stunned": anim(1.0, True, {
            "body": {"rotation": {0.0: [0, 0, -6], 0.5: [0, 0, 6], 1.0: [0, 0, -6]}},
            "head": {"rotation": {0.0: [20, 0, 0], 1.0: [20, 0, 0]}},
            "ram": {"rotation": {0.0: [15, 0, 0], 1.0: [15, 0, 0]}},
        }),
    }
    return "porshnevoy_taran", bones, anims, (2.6, 2.2), 128


# ===================== Боссы (этап 4.4) =====================


def komandor():
    arm_r = [
        C([-12, 33, -5], [6, 6, 10], "marble+gold"),
        C([-11, 27, -2.5], [5, 6, 5]),
        C([-11, 25, -2.5], [5, 2, 5], "gold"),
        C([-11.5, 19, -3], [6, 6, 6], "marble+cyan"),
        C([-11, 16, -2.5], [5, 3, 5], "dark"),
    ]
    leg_r = [
        C([-6, 10, -3], [5, 8, 6]),
        C([-5.5, 8, -2], [4, 2, 4], "dark"),
        C([-6, 8, -3.5], [5, 3, 1], "gold"),
        C([-6, 2, -3], [5, 6, 6], "marble+cyan"),
        C([-6.5, 0, -4.5], [6, 2, 8], "marble+gold"),
    ]
    bones = [
        Bone("body", None, [0, 20, 0], [
            C([-6, 18, -4], [12, 4, 8]),
            C([-5, 22, -3.5], [10, 4, 7], "dark"),
            C([-6.5, 21, -4.5], [13, 1, 9], "gold"),
            C([-7, 26, -5], [14, 12, 10], "marble+cyan"),
            C([-2.5, 31, -6], [5, 5, 1], "gold"),
            C([-3, 8, -5], [6, 13, 1], "red+gold"),
        ]),
        Bone("cape", "body", [0, 38, 5], [C([-7, 10, 5], [14, 28, 1], "red+gold")]),
        Bone("head", "body", [0, 38, 0], [
            C([-4, 38, -4], [8, 9, 8]),
            C([-3, 41, -5], [6, 1, 1], "cyan"),
            C([-1, 42, -5], [2, 4, 1], "gold"),
            C([-4.5, 46, -4.5], [9, 2, 9], "gold"),
            C([-4.5, 48, -4.5], [2, 3, 2], "gold"),
            C([2.5, 48, -4.5], [2, 3, 2], "gold"),
            C([-1, 48, -4.5], [2, 5, 2], "gold"),
            C([-4.5, 48, 2.5], [2, 3, 2], "gold"),
            C([2.5, 48, 2.5], [2, 3, 2], "gold"),
            C([-0.5, 50, -5], [1, 1, 1], "cyan"),
        ]),
        Bone("banner", "body", [0, 38, 6], [
            C([-0.5, 26, 6], [1, 38, 1], "gold"),
            C([-7, 60, 6], [14, 1, 1], "gold"),
            C([-6, 40, 7], [12, 20, 1], "cloth+gold"),
            C([-2, 49, 8], [4, 4, 1], "gold"),
            C([-0.5, 64, 6], [1, 3, 1], "steel"),
        ]),
        Bone("armR", "body", [-8, 36, 0], arm_r),
        Bone("weapon", "armR", [-8.5, 17.5, 0], [
            C([-9, 0, -0.5], [1, 46, 1], "gold"),
            C([-9.5, 35, -8], [2, 11, 7], "steel"),
            C([-9.5, 38, 1], [2, 4, 3], "steel"),
            C([-9, 46, -0.5], [1, 4, 1], "steel"),
        ]),
        Bone("armL", "body", mp([-8, 36, 0]), mirror(arm_r)),
        Bone("shield", "armL", [12, 22, 0], [
            C([12, 8, -7], [2, 22, 14], "marble+gold"),
            C([14, 16, -3], [1, 6, 6], "gold"),
        ]),
        Bone("legR", "body", [-3.5, 18, 0], leg_r),
        Bone("legL", "body", mp([-3.5, 18, 0]), mirror(leg_r)),
    ]
    anims = {
        "idle": biped_idle(3.0, extra={
            "cape": {"rotation": {0.0: [4, 0, 0], 1.5: [7, 0, 0], 3.0: [4, 0, 0]}},
            "banner": {"rotation": {0.0: [0, 0, 0], 1.5: [0, 0, 2], 3.0: [0, 0, 0]}},
        }),
        "walk": biped_walk(1.4, arm=16, leg=24, bob=0.6, extra={"cape": {"rotation": {0.0: [12, 0, 0], 0.7: [18, 0, 0], 1.4: [12, 0, 0]}}}),
        # Удар алебардой сверху
        "attack": anim(0.9, False, {
            "armR": {"rotation": {0.0: [0, 0, 0], 0.4: [-160, 0, 10], 0.55: [20, 0, 0], 0.9: [0, 0, 0]}},
            "body": {"rotation": {0.0: [0, 0, 0], 0.4: [-8, -15, 0], 0.55: [12, 10, 0], 0.9: [0, 0, 0]}},
        }),
        # Фаза 3: серия из трёх ударов с заметными замахами
        "combo": anim(1.8, False, {
            "armR": {"rotation": {0.0: [0, 0, 0], 0.3: [-150, 0, 0], 0.45: [20, 0, 0], 0.75: [-80, -70, 0], 0.9: [-70, 80, 0],
                                  1.25: [-160, 0, 20], 1.45: [30, 0, 0], 1.8: [0, 0, 0]}},
            "body": {"rotation": {0.0: [0, 0, 0], 0.3: [0, -10, 0], 0.45: [10, 10, 0], 0.75: [0, 35, 0], 0.9: [0, -40, 0],
                                  1.25: [-10, 0, 0], 1.45: [15, 0, 0], 1.8: [0, 0, 0]}},
        }),
        # Фаза 2: рывок
        "dash": anim(0.5, True, {
            "body": {"rotation": {0.0: [18, 0, 0], 0.5: [18, 0, 0]}},
            "armR": {"rotation": {0.0: [-60, 0, 0], 0.5: [-60, 0, 0]}},
            "armL": {"rotation": {0.0: [-50, -20, 0], 0.5: [-50, -20, 0]}},
            "legR": {"rotation": {0.0: [40, 0, 0], 0.25: [-40, 0, 0], 0.5: [40, 0, 0]}},
            "legL": {"rotation": {0.0: [-40, 0, 0], 0.25: [40, 0, 0], 0.5: [-40, 0, 0]}},
        }),
        # Зов отрядов: алебарда вверх
        "summon": anim(1.2, False, {
            "armR": {"rotation": {0.0: [0, 0, 0], 0.4: [-170, 0, 0], 0.9: [-170, 0, 0], 1.2: [0, 0, 0]}},
            "head": {"rotation": {0.0: [0, 0, 0], 0.4: [-20, 0, 0], 0.9: [-20, 0, 0], 1.2: [0, 0, 0]}},
        }),
        # Сбрасывает щит
        "shield_drop": anim(0.8, False, {
            "armL": {"rotation": {0.0: [0, 0, 0], 0.3: [-40, 0, -60], 0.8: [0, 0, 0]}},
            "shield": {"scale": {0.0: [1, 1, 1], 0.3: [1, 1, 1], 0.35: [0, 0, 0], 0.8: [0, 0, 0]}},
        }),
    }
    return "komandor_avtomat", bones, anims, (4.0, 4.4), 256


def strazh():
    arm_r = [
        C([-19, 43, -7], [9, 9, 14], "marble+gold"),
        C([-17, 36, -4], [7, 8, 8]),
        C([-17, 33, -4], [7, 3, 8], "gold"),
        C([-18, 24, -5], [9, 9, 10], "marble+gold"),
        C([-17, 20, -4], [7, 4, 8]),
    ]
    blade_r = [C([-15, 21, -27], [3, 2, 24], "cyan"), C([-16, 20.5, -5], [5, 3, 2], "gold")]
    leg_r = [
        C([-9, 14, -4], [8, 10, 8]),
        C([-8.5, 12, -3], [7, 2, 6], "dark"),
        C([-9, 12, -4.5], [8, 3, 1], "gold"),
        C([-9, 3, -4], [8, 9, 8], "marble+cyan"),
        C([-10, 0, -6], [10, 3, 11], "marble+gold"),
    ]
    ring = lambda: [C([-9, 59, 9], [18, 1, 1], "cyan"), C([-9, 29, 9], [18, 1, 1], "cyan"),
                    C([-13, 32, 9], [1, 25, 1], "cyan"), C([12, 32, 9], [1, 25, 1], "cyan")]
    bones = [
        Bone("body", None, [0, 26, 0], [
            C([-8, 24, -5], [16, 6, 10]),
            C([-7, 30, -5], [14, 5, 10], "dark"),
            C([-11, 35, -7], [22, 16, 14], "marble+cyan"),
            C([-10, 50, -6], [20, 1, 12], "gold"),
        ]),
        Bone("core", "body", [0, 43, -7], [
            C([-4, 39, -8], [8, 8, 1], "gold"),
            C([-3, 40, -9], [6, 6, 1], "cyan"),
        ]),
        Bone("head", "body", [0, 51, 0], [
            C([-4, 51, -4], [8, 8, 8]),
            C([-3, 54, -5], [6, 1, 1], "cyan"),
            C([-4.5, 59, -4.5], [9, 2, 9]),
            C([-4.5, 61, -4.5], [2, 2, 2]),
            C([2.5, 61, -4.5], [2, 2, 2]),
            C([-4.5, 61, 2.5], [2, 2, 2]),
            C([2.5, 61, 2.5], [2, 2, 2]),
            C([-1, 56, -5], [2, 2, 1], "gold"),
        ]),
        Bone("rings", "body", [0, 44, 9.5], []),
        Bone("ringA", "rings", [0, 44, 9.5], ring(), rotation=[0, 0, 35]),
        Bone("ringB", "rings", [0, 44, 9.5], ring(), rotation=[0, 0, -35]),
        Bone("armR", "body", [-12, 48, 0], arm_r),
        Bone("weapon", "armR", [-13.5, 22, 0], blade_r),
        Bone("armL", "body", mp([-12, 48, 0]), mirror(arm_r)),
        Bone("weaponL", "armL", mp([-13.5, 22, 0]), mirror(blade_r)),
        Bone("legR", "body", [-5, 24, 0], leg_r),
        Bone("legL", "body", mp([-5, 24, 0]), mirror(leg_r)),
    ]
    spin = {"rings": {"rotation": {0.0: [0, 0, 0], 6.0: [0, 0, 360]}}}
    idle = {"body": {"position": {0.0: [0, 0, 0], 2.0: [0, -0.5, 0], 4.0: [0, 0, 0]}},
            "core": {"scale": {0.0: [1, 1, 1], 2.0: [1.1, 1.1, 1.1], 4.0: [1, 1, 1]}},
            "rings": {"rotation": {0.0: [0, 0, 0], 4.0: [0, 0, 240]}}}
    walk = biped_walk(1.6, arm=14, leg=20, bob=0.8)
    walk["bones"]["rings"] = {"rotation": kf({0.0: [0, 0, 0], 1.6: [0, 0, 96]})}
    anims = {
        "idle": anim(4.0, True, idle),
        "walk": walk,
        # Двойной удар клинками
        "attack": anim(1.0, False, {
            "armR": {"rotation": {0.0: [0, 0, 0], 0.35: [-60, -50, 0], 0.55: [-60, 60, 0], 1.0: [0, 0, 0]}},
            "armL": {"rotation": {0.0: [0, 0, 0], 0.45: [-60, 50, 0], 0.65: [-60, -60, 0], 1.0: [0, 0, 0]}},
            "body": {"rotation": {0.0: [0, 0, 0], 0.35: [0, 20, 0], 0.65: [0, -20, 0], 1.0: [0, 0, 0]}},
        }),
        # Фаза 2: удар по линии — оба клинка вверх и вниз
        "line": anim(1.2, False, {
            "armR": {"rotation": {0.0: [0, 0, 0], 0.6: [-150, 0, 0], 0.75: [-10, 0, 0], 1.2: [0, 0, 0]}},
            "armL": {"rotation": {0.0: [0, 0, 0], 0.6: [-150, 0, 0], 0.75: [-10, 0, 0], 1.2: [0, 0, 0]}},
            "body": {"rotation": {0.0: [0, 0, 0], 0.6: [-12, 0, 0], 0.75: [15, 0, 0], 1.2: [0, 0, 0]}},
        }),
        # Фаза 1: разгон щитом вперёд
        "charge": anim(0.6, True, {
            "body": {"rotation": {0.0: [15, 0, 0], 0.6: [15, 0, 0]}},
            "armR": {"rotation": {0.0: [-70, 20, 0], 0.6: [-70, 20, 0]}},
            "armL": {"rotation": {0.0: [-70, -20, 0], 0.6: [-70, -20, 0]}},
            "legR": {"rotation": {0.0: [35, 0, 0], 0.3: [-35, 0, 0], 0.6: [35, 0, 0]}},
            "legL": {"rotation": {0.0: [-35, 0, 0], 0.3: [35, 0, 0], 0.6: [-35, 0, 0]}},
            "rings": {"rotation": {0.0: [0, 0, 0], 0.6: [0, 0, 180]}},
        }),
        "stunned": anim(1.0, True, {
            "body": {"rotation": {0.0: [0, 0, -5], 0.5: [0, 0, 5], 1.0: [0, 0, -5]}},
            "head": {"rotation": {0.0: [25, 0, 0], 1.0: [25, 0, 0]}},
            "armR": {"rotation": {0.0: [10, 0, 10], 1.0: [10, 0, 10]}},
            "armL": {"rotation": {0.0: [10, 0, -10], 1.0: [10, 0, -10]}},
        }),
        # Фаза 3: перегрузка — руки в стороны, ядро пульсирует
        "overload": anim(0.8, True, {
            "armR": {"rotation": {0.0: [0, 0, 60], 0.8: [0, 0, 60]}},
            "armL": {"rotation": {0.0: [0, 0, -60], 0.8: [0, 0, -60]}},
            "core": {"scale": {0.0: [1, 1, 1], 0.4: [1.6, 1.6, 1.6], 0.8: [1, 1, 1]}},
            "head": {"rotation": {0.0: [-15, 0, 0], 0.8: [-15, 0, 0]}},
        }),
        # Кольцо щита ломается
        "shield_break": anim(0.8, False, {
            "rings": {"scale": {0.0: [1, 1, 1], 0.3: [1.4, 1.4, 1.4], 0.4: [0, 0, 0], 0.8: [0, 0, 0]}},
            "body": {"rotation": {0.0: [0, 0, 0], 0.3: [-10, 0, 0], 0.8: [0, 0, 0]}},
        }),
    }
    return "strazh_citadeli", bones, anims, (5.0, 5.0), 256


# Модели в новом стиле (материальная покраска); остальные — пока в старом
STYLE_V2 = {"klinkovik"}

MOBS = [klinkovik, topornik, snayper, remontny, taran, komandor, strazh]


def main(root):
    geo_dir = os.path.join(root, "assets", "moon_dark", "geo")
    anim_dir = os.path.join(root, "assets", "moon_dark", "animations")
    tex_dir = os.path.join(root, "assets", "moon_dark", "textures", "entity", "castellan")
    for d in (geo_dir, anim_dir, tex_dir):
        os.makedirs(d, exist_ok=True)
    for i, make in enumerate(MOBS):
        name, bones, anims, bounds, width = make()
        names = {b.name for b in bones}
        for a in anims.values():
            for bone in a["bones"]:
                assert bone in names, (name, bone)
        th = pack(bones, width)
        tw = width
        check_uv(bones, tw, th)
        painter = paint2 if name in STYLE_V2 else paint
        with open(os.path.join(geo_dir, f"{name}.geo.json"), "w", encoding="utf-8") as f:
            json.dump(geo_json(name, bones, tw, th, bounds), f, indent=1)
        with open(os.path.join(anim_dir, f"{name}.animation.json"), "w", encoding="utf-8") as f:
            json.dump({"format_version": "1.8.0", "animations": {f"{name}.{k}": v for k, v in anims.items()}}, f, indent=1)
        for variant, suffix in (("normal", ""), ("shadow", "_shadow")):
            px, glow = painter(bones, tw, th, variant, 1000 + i)
            write_png(os.path.join(tex_dir, f"{name}{suffix}.png"), tw, th, px)
            write_png(os.path.join(tex_dir, f"{name}{suffix}_glowmask.png"), tw, th, glow)
        cubes = sum(len(b.cubes) for b in bones)
        print(f"{name:18s} костей {len(bones):2d} кубов {cubes:3d} текстура {tw}x{th} анимаций {len(anims)}")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "src/main/resources")
