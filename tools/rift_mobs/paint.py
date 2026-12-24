"""
Покраска мобов Аскадара и Малхора: те же холсты и разрешение, что у Кастелана (castellan_mobs/hd.py),
свои материалы — звёздная чешуя, золотые пластины, ледяной кристалл, перепонка; камень Пустоты.
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "castellan_mobs"))
import hd  # noqa: E402

GOLD = {"marble_hi": (255, 236, 170), "gold": (214, 160, 62), "gold_hi": (255, 230, 146), "gold_lo": (116, 74, 26), "line": (22, 18, 30)}
VGOLD = {"marble_hi": (150, 104, 206), "gold": (96, 56, 142), "gold_hi": (192, 138, 244), "gold_lo": (38, 18, 62), "line": (8, 5, 14)}
PAL = {
    "askadar": {
        "normal": {**GOLD, "scale": (38, 44, 82), "scale_hi": (78, 88, 146), "scale_lo": (17, 19, 42), "star": (255, 238, 178), "star2": (150, 196, 255),
                   "belly": (222, 188, 112), "belly_hi": (252, 232, 172), "belly_lo": (146, 104, 48), "wing": (22, 32, 84), "wing_hi": (74, 108, 196),
                   "ice": (160, 204, 244), "ice_hi": (236, 250, 255), "ice_lo": (84, 122, 190), "eye": (255, 236, 150), "eye_hi": (255, 255, 236),
                   "maw": (255, 122, 24), "maw_hi": (255, 226, 120), "maw_lo": (140, 34, 10)},
        "shadow": {**VGOLD, "scale": (30, 26, 42), "scale_hi": (74, 62, 104), "scale_lo": (10, 8, 17), "star": (196, 130, 255), "star2": (236, 208, 255),
                   "belly": (64, 44, 96), "belly_hi": (112, 82, 160), "belly_lo": (28, 16, 46), "wing": (24, 12, 44), "wing_hi": (104, 52, 176),
                   "ice": (130, 74, 214), "ice_hi": (226, 196, 255), "ice_lo": (58, 24, 112), "eye": (190, 110, 255), "eye_hi": (246, 226, 255),
                   "maw": (150, 60, 246), "maw_hi": (232, 196, 255), "maw_lo": (54, 14, 108)},
    },
    "malkhor": {
        "normal": {**VGOLD, "stone": (44, 38, 56), "stone_hi": (92, 82, 116), "stone_lo": (17, 14, 24), "bone": (206, 200, 214), "bone_hi": (244, 240, 250),
                   "bone_lo": (120, 112, 136), "void": (140, 62, 240), "void_hi": (232, 200, 255), "void_lo": (52, 18, 104), "cloth": (32, 24, 46), "cloth_hi": (70, 52, 100)},
        "shadow": {**VGOLD, "stone": (24, 20, 32), "stone_hi": (64, 54, 86), "stone_lo": (8, 6, 12), "bone": (58, 48, 78), "bone_hi": (108, 92, 144),
                   "bone_lo": (26, 20, 38), "void": (170, 92, 255), "void_hi": (242, 220, 255), "void_lo": (66, 26, 128), "cloth": (18, 13, 27), "cloth_hi": (54, 38, 82)},
        # Белая фигура арены данжа: мрамор, золото, синяя энергия
        "white": {**GOLD, "line": (52, 42, 36), "stone": (226, 225, 226), "stone_hi": (255, 254, 250), "stone_lo": (160, 163, 178), "bone": (214, 160, 62), "bone_hi": (255, 230, 146),
                  "bone_lo": (116, 74, 26), "void": (70, 190, 250), "void_hi": (224, 250, 255), "void_lo": (22, 92, 160), "cloth": (44, 74, 150), "cloth_hi": (104, 144, 220)},
    },
}


def lerp(f, k, a, b):
    k = np.clip(k, 0, 1)[..., None]
    return np.array(a, float) * (1 - k) + np.array(b, float) * k


def bevel(f, hi, lo, t=0.24, k=0.6):
    f.blend(np.where((f.y < t) | (f.x < t * 0.7), k, 0), hi)
    f.blend(np.where((f.h - f.y < t) | (f.w - f.x < t * 0.7), k, 0), lo)


def stars(f, density, line=False):
    """Звёздная пыль; line — созвездие тонкими золотыми линиями."""
    p, r = f.pal, f.rnd
    for _ in range(int(f.w * f.h * density) + (r.random() < 0.5)):
        x, y = r.uniform(0.3, f.w - 0.3), r.uniform(0.3, f.h - 0.3)
        big = r.random() < 0.25
        d = np.hypot(f.x - x, f.y - y)
        f.blend(0.35 * np.exp(-d / 0.3), p["star2"])
        f.put(d < (0.2 if big else 0.13), p["star"] if r.random() < 0.6 else p["star2"], True)
    if line and f.w >= 4 and f.h >= 4:
        n = 3 + int(f.w * f.h / 30)
        pts = sorted((r.uniform(0.7, f.w - 0.7), r.uniform(0.7, f.h - 0.7)) for _ in range(min(n, 6)))
        d = f.dist(pts)
        f.blend(0.25 * np.exp(-d / 0.3), p["star"])
        f.put(d < 0.07, p["star"], True)
        for x, y in pts:
            f.put(np.hypot(f.x - x, f.y - y) < 0.24, p["star"], True)


def scale(f, face, name):
    p = f.pal
    s = 1.7
    row = np.floor(f.y / s)
    u, v = (f.x / s + 0.5 * (row % 2)) % 1, (f.y / s) % 1
    curve = v - 0.55 * np.sqrt(np.clip(1 - (2 * u - 1) ** 2, 0, 1))  # нижний край чешуи — дуга
    f.col[:] = lerp(f, 0.35 + 0.25 * f.noise(2.6) + 0.35 * (1 - f.y / f.h), p["scale_lo"], p["scale"])
    f.blend(np.where((curve > -0.12) & (curve < 0.06), 0.55, 0), p["scale_lo"])
    f.blend(np.where((curve > 0.06) & (curve < 0.2), 0.45, 0), p["scale_hi"])
    f.blend(0.4 * np.exp(-f.edge() / 0.5), p["scale_lo"])
    if face == "up":
        f.blend(np.full(f.x.shape, 0.14), p["scale_hi"])
    stars(f, 0.02 if name != "con" else 0.03, name == "con" and face != "down")


def belly(f):
    p = f.pal
    t = (f.y / 1.7) % 1
    f.col[:] = lerp(f, 1 - t, p["belly_lo"], p["belly"])
    f.blend(np.where((t > 0.08) & (t < 0.3), 0.7, 0), p["belly_hi"])
    f.blend(np.where(t < 0.08, 0.8, 0), p["line"])
    f.blend(0.5 * (np.abs(f.x / f.w - 0.5) * 2) ** 3, p["belly_lo"])


def plate(f, face, name):
    """Золотая пластина: литой блик, тёмный шов, гравировка."""
    p = f.pal
    f.gold()
    if min(f.w, f.h) < 4 or face in ("up", "down"):
        return
    f.frame(0.4)
    if name == "star":
        cx, cy = f.w / 2, f.h / 2
        r, a = np.hypot(f.x - cx, f.y - cy), np.arctan2(f.y - cy, f.x - cx)
        k = min(f.w, f.h) * 0.36
        ray = k * (0.42 + 0.58 * np.abs(np.cos(a * 4)) ** 3)
        f.put(r < ray + 0.2, p["line"])
        f.put(r < ray, p["gold_hi"])
        f.put(r < k * 0.3, p["star"], True)
    else:
        for i in range(1, int(f.h // 3) + 1):
            y = i * f.h / (int(f.h // 3) + 1)
            f.groove([(0.7, y), (f.w / 2, y + 0.6), (f.w - 0.7, y)], 0.14)


def ice(f, face):
    p = f.pal
    t = f.y / f.h
    f.col[:] = lerp(f, t, p["ice_hi"], p["ice_lo"])
    facet = np.floor((f.x + f.y * 0.35) / max(0.8, f.w / 2.6)).astype(int) % 2 == 0
    f.blend(np.where(facet, 0.4, 0), p["ice"])
    f.put(f.edge() < 0.16, p["ice_hi"], True)
    f.put(np.abs(f.x - f.w * 0.42 - (f.y - f.h / 2) * 0.12) < 0.1, p["ice_hi"], True)
    f.lit[t < 0.35] = True


def wing(f, face):
    p = f.pal
    n = 0.5 + 0.5 * f.noise(5) + 0.25 * f.noise(1.8)
    f.col[:] = lerp(f, n * 0.8, p["wing"], p["wing_hi"])
    f.blend(0.55 * np.clip(f.y / f.h, 0, 1), p["scale_lo"])
    for i in range(1, 4):  # складки от плеча
        f.blend(np.where(f.dist([(0, 0), (f.w * i / 3.2, f.h)]) < 0.16, 0.5, 0), p["scale_lo"])
    # Рваный нижний край
    edge = f.h - 0.8 - 1.4 * np.abs(np.sin(f.x / f.w * math.pi * 3))
    f.alpha[f.y > edge] = False
    f.put((f.y > edge - 0.35) & (f.y <= edge), p["gold"])
    stars(f, 0.035, True)


def eye(f):
    f.col[:] = f.pal["eye"]
    f.lit[:] = True
    f.put(f.edge() > min(f.w, f.h) * 0.28, f.pal["eye_hi"], True)


def maw(f):
    p = f.pal
    d = np.hypot((f.x / f.w - 0.5) * 2, (f.y / f.h - 0.5) * 2)
    f.col[:] = lerp(f, 1 - d, p["maw_lo"], p["maw_hi"])
    f.blend(0.4 + 0.4 * f.noise(0.9), p["maw"])
    f.lit[:] = True


def core(f):
    p = f.pal
    cx, cy = f.w / 2, f.h / 2
    r, a = np.hypot(f.x - cx, f.y - cy), np.arctan2(f.y - cy, f.x - cx)
    f.gold()
    k = min(f.w, f.h) * 0.48
    ray = k * (0.5 + 0.5 * np.abs(np.cos(a * 2)) ** 2)
    f.put(r < ray, p["ice"], True)
    f.put(r < ray * 0.7, p["ice_hi"], True)
    f.put(r < k * 0.22, p["star"], True)


def teeth(f, face):
    p = f.pal
    if face in ("up", "down"):
        f.col[:] = p["gold_lo"]
        return
    t = (f.x / 0.9) % 1
    f.col[:] = lerp(f, f.y / f.h, p["belly_hi"], p["belly"])
    f.alpha[f.y / f.h > 1 - np.abs(t - 0.5) * 1.6 + 0.15] = False


def cracks(f, n, color, hot, lit=True):
    r = f.rnd
    for _ in range(n):
        x, y, a = r.uniform(0, f.w), r.choice((0, f.h)), r.uniform(0, math.tau)
        pts = [(x, y)]
        a = math.pi / 2 if y == 0 else -math.pi / 2
        for _ in range(r.randint(3, 7)):
            a += r.uniform(-0.8, 0.8)
            x, y = x + math.cos(a) * 1.1, y + math.sin(a) * 1.1
            pts.append((x, y))
        d = f.dist(pts)
        if lit:
            f.blend(0.45 * np.exp(-d / 0.35), color)
        f.put(d < 0.13, color, lit)
        if hot is not None:
            f.put(d < 0.05, hot, lit)


def stone(f, face, name):
    p = f.pal
    f.col[:] = lerp(f, 0.4 + 0.3 * f.noise(2.8) + 0.18 * f.noise(0.9) + 0.25 * (0.5 - f.y / f.h), p["stone_lo"], p["stone"])
    f.blend(0.5 * np.clip(f.noise(1.6) - 0.45, 0, 1), p["stone_hi"])
    bevel(f, p["stone_hi"], p["stone_lo"])
    if name == "crack":
        cracks(f, max(1, round(f.w * f.h / 45)), p["void"], p["void_hi"])
    elif name == "rune" and min(f.w, f.h) >= 4 and face not in ("up", "down"):
        cx, cy, k = f.w / 2, f.h / 2, min(f.w, f.h) * 0.3
        f.put(np.abs(np.abs(f.x - cx) + np.abs(f.y - cy) - k) < 0.16, p["void"], True)
        f.put((np.abs(f.x - cx) < 0.12) & (np.abs(f.y - cy) < k * 1.5), p["void"], True)
        f.put(np.hypot(f.x - cx, f.y - cy) < k * 0.3, p["void_hi"], True)
    elif name == "band":
        f.band([(0, 0.5), (f.w, 0.5)], 0.5)
        f.band([(0, f.h - 0.5), (f.w, f.h - 0.5)], 0.5)


def bone(f, face):
    p = f.pal
    f.col[:] = lerp(f, 0.55 + 0.3 * f.noise(2.2) - 0.35 * (f.y / f.h - 0.5), p["bone_lo"], p["bone"])
    bevel(f, p["bone_hi"], p["bone_lo"])
    cracks(f, max(1, round(f.w * f.h / 60)), p["stone_lo"], None, False)


def void(f):
    p = f.pal
    n = 0.5 + 0.5 * f.noise(1.6) + 0.3 * f.noise(0.7)
    f.col[:] = lerp(f, n, p["void_lo"], p["void"])
    f.blend(np.clip(n - 0.75, 0, 1) * 2, p["void_hi"])
    f.lit[:] = True


def cloth(f, face):
    p = f.pal
    fold = 0.5 + 0.5 * np.sin(f.x * 2.4 + f.noise(3) * 1.5)
    f.col[:] = lerp(f, fold * (1 - 0.5 * f.y / f.h), p["cloth"], p["cloth_hi"])
    if face not in ("up", "down"):
        edge = f.h - 0.5 - 1.6 * np.abs(np.sin(f.x * 1.3 + 0.7))
        f.alpha[f.y > edge] = False
        f.put((f.y > edge - 0.3) & (f.y <= edge), p["void"], True)


def design(f, face, mat):
    base, _, name = mat.partition("@")
    if base == "scale":
        scale(f, face, name)
    elif base == "belly":
        belly(f)
    elif base == "plate":
        plate(f, face, name)
    elif base in ("gold", "claw"):
        f.gold()
    elif base == "ice":
        ice(f, face)
    elif base == "wing":
        wing(f, face)
    elif base == "eye":
        eye(f)
    elif base == "maw":
        maw(f)
    elif base == "core":
        core(f)
    elif base == "teeth":
        teeth(f, face)
    elif base == "stone":
        stone(f, face, name)
    elif base == "bone":
        bone(f, face)
    elif base == "void":
        void(f)
    elif base == "cloth":
        cloth(f, face)
    else:
        raise ValueError(mat)


def paint(bones, tw, th, theme, variant, seed, faces):
    hd.PAL, hd.design = PAL[theme], design
    return hd.paint_hd(bones, tw, th, variant, seed, faces)
