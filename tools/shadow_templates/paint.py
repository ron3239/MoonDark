"""Покраска шаблонных теневых воинов (refs warrior_healer / warrior_tank / warrior_artisan): уголь, сирень, трещины."""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "castellan_mobs"))
import hd  # noqa: E402

P = {
    "line": (9, 7, 13), "char": (36, 34, 44), "char_hi": (64, 60, 78), "char_lo": (15, 14, 20), "lilac": (158, 124, 190), "lilac_lo": (92, 66, 122),
    "grey": (96, 88, 106), "grey_lo": (48, 42, 56), "void": (156, 78, 246), "void_hi": (238, 212, 255), "void_lo": (66, 24, 124),
    "bone": (206, 196, 180), "bone_lo": (138, 124, 122), "steel": (34, 32, 42), "steel_hi": (84, 80, 98), "steel_lo": (12, 11, 17), "silver": (152, 152, 166), "silver_lo": (76, 76, 92),
    "indigo": (48, 38, 78), "indigo_hi": (86, 72, 122), "indigo_lo": (24, 18, 42), "skin": (140, 120, 128), "skin_lo": (96, 80, 92),
    "leather": (76, 54, 42), "leather_hi": (112, 82, 62), "leather_lo": (40, 27, 22), "copper": (200, 112, 64), "copper_hi": (250, 184, 128), "copper_lo": (108, 50, 26),
    "amber": (255, 164, 40), "amber_hi": (255, 236, 160), "amber_lo": (176, 84, 10), "wood": (92, 62, 40), "wood_lo": (48, 30, 20), "bark": (30, 26, 36), "bark_hi": (62, 54, 74),
    # имена, которых ждёт hd
    "marble": (36, 34, 44), "marble_hi": (64, 60, 78), "marble_lo": (15, 14, 20), "gold": (152, 152, 166), "gold_hi": (214, 214, 226), "gold_lo": (70, 70, 86),
    "cyan": (156, 78, 246), "cyan_hi": (238, 212, 255), "cyan_lo": (66, 24, 124),
}
SIDES = ("north", "south", "east", "west")


def mix(k, a, b):
    k = np.clip(k, 0, 1)[..., None]
    return np.array(a, float) * (1 - k) + np.array(b, float) * k


def base(f, lo, mid, hi, fold=0.0):
    k = 0.55 + 0.22 * f.noise(2.6) + 0.12 * f.noise(0.8) - 0.3 * (f.y / f.h - 0.5)
    if fold:
        k = k + fold * np.sin(f.x * 2.1 + f.noise(3))
    f.col[:] = mix(k, P[lo], P[mid])
    f.blend(np.where((f.y < 0.22) | (f.x < 0.18), 0.55, 0), P[hi])
    f.blend(np.where((f.h - f.y < 0.22) | (f.w - f.x < 0.18), 0.6, 0), P[lo])


def trim(f, pts, width=0.55, c="lilac"):
    d = f.dist(pts)
    f.put(d < width / 2 + 0.14, P["line"])
    f.put(d < width / 2, P[c])
    f.blend(np.where((d < width / 2) & (d > width / 4), 0.35, 0), P[c + "_lo"] if c + "_lo" in P else P["line"])


def cracks(f, n, c="void", hot="void_hi", start=None):
    r = f.rnd
    for _ in range(n):
        x, y = start or (r.uniform(f.w * 0.2, f.w * 0.8), r.uniform(f.h * 0.15, f.h * 0.6))
        for a in (r.uniform(0, math.tau),) * 1 + (r.uniform(0, math.tau),):
            pts, px, py = [(x, y)], x, y
            for _ in range(r.randint(3, 6)):
                a += r.uniform(-0.9, 0.9)
                px, py = px + math.cos(a) * 0.95, py + math.sin(a) * 0.95
                pts.append((px, py))
            d = f.dist(pts)
            f.blend(0.4 * np.exp(-d / 0.4), P[c])
            f.put(d < 0.14, P[c], True)
            f.put(d < 0.05, P[hot], True)


def runes(f, y, x0=0.4, x1=None, size=1.0):
    """Строка знаков: короткие штрихи на сетке."""
    r, x = f.rnd, x0
    x1 = f.w - 0.4 if x1 is None else x1
    while x + size * 0.55 < x1:
        a, b = size * 0.55, size
        pts = [(x, y), (x + a, y), (x, y + b / 2), (x + a, y + b / 2), (x, y + b), (x + a, y + b)]
        for _ in range(3):
            f.put(f.dist(r.sample(pts, 2)) < 0.085, P["void"], True)
        x += size * 0.95


def rag(f, amp=1.6):
    edge = f.h - 0.4 - amp * np.abs(np.sin(f.x * 1.9 + f.rnd.uniform(0, 3))) - 0.4 * np.abs(np.sin(f.x * 5))
    f.alpha[f.y > edge] = False


def design(f, face, mat):
    b, _, name = mat.partition("@")
    w, h, side = f.w, f.h, face in SIDES
    if face == "down" and (name in ("cape", "tasset", "shield") or b == "tatter"):
        f.alpha[:] = False  # нижний край вырезан фигурно — плоского дна нет
        return
    if b in ("char", "indigo"):
        base(f, b + "_lo", b, b + "_hi", 0.12)
        if name == "hem" and side:
            trim(f, [(0, h - 0.4), (w, h - 0.4)])
        elif name == "top" and side:
            trim(f, [(0, 0.4), (w, 0.4)])
        elif name == "rim":
            f.put(f.edge() < 0.62, P["line"])
            f.put(f.edge() < 0.5, P["lilac"])
        elif name == "front" and face == "north":
            for x in (w * 0.24, w * 0.76):
                trim(f, [(x, 0), (x, h)], 0.4)
            cracks(f, 2, start=(w / 2, h * 0.36))
        elif name == "cape":
            if face in ("north", "south"):
                f.alpha &= f.poly([(0, 0), (w, 0), (w, h * 0.72), (w / 2, h), (0, h * 0.72)])
                trim(f, [(0.35, 0), (0.35, h * 0.7), (w / 2, h - 0.45), (w - 0.35, h * 0.7), (w - 0.35, 0)], 0.5)
                cracks(f, 3, start=(w / 2, h * 0.3))
                for i in range(int(h * 0.55)):
                    runes(f, 0.4 + i * 1.1, 0.85, 1.7, 0.8)
                    runes(f, 0.4 + i * 1.1, w - 1.6, w - 0.7, 0.8)
            else:
                f.alpha &= f.y < h * 0.72
        elif name == "tasset" and side:
            if face in ("north", "south"):
                f.alpha &= f.poly([(0, 0), (w, 0), (w, h * 0.7), (w / 2, h), (0, h * 0.7)])
                trim(f, [(0.3, 0), (0.3, h * 0.68), (w / 2, h - 0.4), (w - 0.3, h * 0.68), (w - 0.3, 0)], 0.4)
            else:
                f.alpha &= f.y < h * 0.7
    elif b == "tatter":
        base(f, "grey_lo", "grey", "lilac", 0.25)
        if side:
            rag(f)
            if name == "rune":
                for i in range(int(h // 1.4)):
                    runes(f, 0.6 + i * 1.4, w / 2 - 0.4, w / 2 + 0.6, 0.85)
    elif b == "wrap":
        t = ((f.y + f.x * 0.25) / 1.1) % 1
        f.col[:] = mix(0.7 - 0.5 * t + 0.15 * f.noise(1), P["char_lo"], P["grey_lo"])
        f.put(t < 0.12, P["line"])
    elif b == "glove":
        base(f, "line", "char_lo", "char")
        if name == "lava":
            cracks(f, max(2, int(w * h / 6)), "amber", "amber_hi")
        elif name == "rune" and side:
            runes(f, h * 0.3, 0.4, None, 0.8)
    elif b == "boot":
        base(f, "char_lo", "char", "char_hi")
        if side:
            f.blend(np.where(f.h - f.y < 0.7, 0.8, 0), P["line"])
    elif b == "mask":
        f.col[:] = mix(0.8 + 0.2 * f.noise(2) - 0.4 * (np.abs(f.x / w - 0.5) * 2) ** 2, P["bone_lo"], P["bone"])
        if face == "north":
            for x in (w * 0.27, w * 0.73):
                d = np.hypot((f.x - x) / 1.05, (f.y - h * 0.42) / 0.62)
                f.put(d < 1, P["line"])
                f.put(d < 0.5, P["void"], True)
                f.put(d < 0.24, P["void_hi"], True)
            f.put((np.abs(f.x - w * 0.73) < 0.12) & (np.abs(f.y - h * 0.42) > 0.7), P["void"], True)
            f.blend(np.where((np.abs(f.x - w / 2) < 0.5) & (f.y > h * 0.4) & (f.y < h * 0.62), 0.35, 0), P["bone_lo"])
            f.blend(np.where((np.abs(f.x - w / 2) < 0.9) & (np.abs(f.y - h * 0.8) < 0.12), 0.7, 0), P["bone_lo"])
    elif b == "steel":
        base(f, "steel_lo", "steel", "steel_hi")
        if name == "edge" and side:
            f.band([(0, 0.35), (w, 0.35)], 0.55)
            f.band([(0, h - 0.35), (w, h - 0.35)], 0.55)
        elif name == "low" and side:
            f.band([(0, h - 0.4), (w, h - 0.4)], 0.65)
            cracks(f, 1)
        elif name == "chest" and side:
            if face == "north":
                f.band([(0, h * 0.62), (w * 0.3, h * 0.72), (w / 2, h * 0.62), (w * 0.7, h * 0.72), (w, h * 0.62)], 0.5)
                f.band([(0.4, 0.4), (w / 2, h * 0.2), (w - 0.4, 0.4)], 0.6)
                cracks(f, 4, start=(w / 2, h * 0.42))
                f.put(np.hypot(f.x - w / 2, f.y - h * 0.42) < 0.7, P["void_hi"], True)
            elif face == "south":
                for s in (-1, 1):
                    c = w / 2
                    f.circuit([(c + s * 1.4, 0.6), (c + s * 1.4, h * 0.22), (c + s * 3.4, h * 0.34), (c + s * 3.4, h * 0.5), (c + s * 1.6, h * 0.62), (c + s * 1.6, h - 0.8)], 0.3, [(c + s * 3.4, h * 0.42)])
                f.groove([(w / 2, 0), (w / 2, h)])
        elif name == "helm":
            f.blend(0.35 * np.exp(-np.hypot(f.x - w * 0.35, f.y - h * 0.2) / 1.2), P["silver"])
            if face == "north":
                f.put((np.abs(f.y - h * 0.44) < 0.85) & (np.abs(f.x - w / 2) < w * 0.41), P["silver_lo"])
                slit = (np.abs(f.y - h * 0.44) < 0.55) & (np.abs(f.x - w / 2) < w * 0.37)
                f.put(slit | ((np.abs(f.x - w / 2) < 0.5) & (f.y > h * 0.44)), P["line"])
                f.put((np.abs(f.y - h * 0.44) < 0.3) & (np.abs(f.x - w / 2) < w * 0.32), P["void"], True)
                f.put((np.abs(f.y - h * 0.42) < 0.18) & (np.abs(f.x - w / 2) < w * 0.16), P["void_hi"], True)
                f.groove([(w * 0.2, h), (w * 0.3, h * 0.6)])
                f.groove([(w * 0.8, h), (w * 0.7, h * 0.6)])
        elif name == "shield":
            if face in ("north", "south"):
                f.alpha &= f.poly([(0, 0), (w, 0), (w, h * 0.72), (w / 2, h), (0, h * 0.72)])
                if face == "north":
                    path = [(1.3, 1.3), (1.3, h * 0.7), (w / 2, h - 1.9), (w - 1.3, h * 0.7), (w - 1.3, 1.3), (1.3, 1.3)]
                    f.circuit(path, 0.55)
                    f.groove([(w / 2, 1.8), (w / 2, h - 2.6)])
                    for y in (h * 0.3, h * 0.42):
                        f.circuit([(1.3, y), (2.8, y)], 0.3)
                        f.circuit([(w - 1.3, y), (w - 2.8, y)], 0.3)
                    cracks(f, 2)
                else:
                    f.band([(1, h * 0.35), (w - 1, h * 0.35)], 0.9)
            elif side:
                f.alpha &= f.y < h * 0.74
        elif name == "crack":
            cracks(f, max(1, round(w * h / 26)))
    elif b == "silver":
        f.gold()
    elif b == "crystal":
        t = f.y / h
        f.col[:] = mix(t, P["void_hi"], P["void"])
        f.blend(np.where(np.floor((f.x + f.y * 0.4) / max(0.8, w / 2.4)).astype(int) % 2 == 0, 0.4, 0), P["void_lo"])
        f.put(f.edge() < 0.14, P["void_hi"])
        f.lit[:] = True
    elif b == "orb":
        d = np.hypot((f.x / w - 0.5) * 2, (f.y / h - 0.5) * 2)
        a = np.arctan2(f.y - h / 2, f.x - w / 2)
        f.col[:] = mix(1 - d, P["void"], P["void_hi"])
        f.blend(0.5 * np.clip(np.sin(a * 2 + d * 6), 0, 1), P["lilac"])
        f.lit[:] = True
    elif b == "lantern":
        f.col[:] = P["char_lo"]
        if side:
            f.put(f.edge() > 0.35, P["void"], True)
            f.put(np.hypot(f.x - w / 2, f.y - h * 0.6) < min(w, h) * 0.24, P["void_hi"], True)
    elif b == "bark":
        t = np.sin((f.x + f.y * 0.7) * 4)
        f.col[:] = mix(0.5 + 0.4 * t, P["line"], P["bark"])
        f.blend(np.where(t > 0.75, 0.6, 0), P["bark_hi"])
    elif b == "skin":
        base(f, "skin_lo", "skin", "skin")
    elif b == "amber":
        f.col[:] = P["copper"]
        f.blend(np.where((f.y < 0.25) | (f.x < 0.25), 0.8, 0), P["copper_hi"])
        if face == "north":
            glass = (f.edge() > 0.42) & ~((np.abs(f.x - w / 2) < 0.9) & (f.y > h * 0.7))
            f.put(glass, mix(f.y / h, P["amber_hi"], P["amber"])[0:f.H, 0:f.W], True)
            f.put(glass & (np.abs(f.x - f.y * 0.7 - w * 0.2) < 0.3), P["amber_hi"], True)
    elif b == "copper":
        f.col[:] = mix(0.5 + 0.5 * np.sin(f.y / h * math.pi) + 0.1 * f.noise(1), P["copper_lo"], P["copper"])
        f.blend(np.where((f.y < 0.25) | (f.x < 0.2), 0.8, 0), P["copper_hi"])
    elif b == "leather":
        base(f, "leather_lo", "leather", "leather_hi")
        if name == "apron" and face == "north":
            f.put((np.abs(f.edge() - 0.5) < 0.07) & (np.sin((f.x + f.y) * 7) > 0), P["leather_hi"])
            for x, y in ((0.9, 0.8), (w - 0.9, 0.8), (0.9, h * 0.55), (w - 0.9, h * 0.55)):
                f.put(np.hypot(f.x - x, f.y - y) < 0.34, P["copper"])
            cracks(f, 2, start=(w / 2, h * 0.16))
            f.groove([(w * 0.24, h * 0.24), (w * 0.24, h * 0.4), (w * 0.76, h * 0.4), (w * 0.76, h * 0.24), (w * 0.24, h * 0.24)])
            runes(f, h - 2.4, 1.0, w - 1, 1.2)
            rag(f, 0.5)
    elif b == "wood":
        f.col[:] = mix(0.6 + 0.3 * np.sin(f.x * 5 + f.noise(2)) + 0.2 * f.noise(1), P["wood_lo"], P["wood"])
    elif b == "iron":
        base(f, "steel_lo", "silver_lo", "silver")
    else:
        raise ValueError(mat)


def paint(bones, tw, th, seed, faces):
    hd.PAL, hd.design = {"normal": P}, design
    return hd.paint_hd(bones, tw, th, "normal", seed, faces)
