"""
Покраска конструктов Цитадели в плотности Minecraft: один пиксель текстуры на пиксель модели, как у ванильных мобов.
Геометрия, развёртка и анимации прежние.

Каждая грань рисуется в непрерывных координатах (пиксели модели) с избыточной выборкой, затем каждый
пиксель текстуры выбирает материал голосованием: узкие важные линии (голубые каналы, золотая окантовка)
весят больше фона, поэтому не размываются, а мелкая фактура уходит. Цвет — ступени палитры материала.
Стиль — референс docs/refs/klinkovik.jpg: мрамор, золотая окантовка, голубые каналы, золотые диски
суставов, тёмная механика под пластинами. Модификатор «@имя» в материале куба выбирает рисунок детали.
"""
import math
import random

import numpy as np
from PIL import Image, ImageDraw

SCALE = 1       # пикселей текстуры на пиксель модели (1 — плотность ванильных мобов)
SS = 16         # выборок на пиксель текстуры
K = SCALE * SS  # выборок на пиксель модели

PAL = {
    "normal": {
        "marble": (232, 231, 230), "marble_hi": (255, 254, 250), "marble_lo": (168, 170, 182), "cloud": (190, 194, 208), "vein": (128, 132, 150),
        "gold": (205, 156, 62), "gold_hi": (255, 232, 150), "gold_lo": (112, 72, 24), "line": (52, 42, 36),
        "metal": (74, 68, 66), "metal_hi": (132, 122, 112), "metal_lo": (28, 25, 26),
        "cyan": (70, 222, 250), "cyan_hi": (222, 254, 255), "cyan_lo": (20, 118, 158), "void": (14, 20, 28),
        "blade": (190, 232, 242), "blade_hi": (240, 254, 255), "blade_lo": (112, 178, 202),
        "cloth": ((150, 148, 156), (220, 217, 210), (246, 244, 238)), "red": ((78, 14, 22), (158, 34, 40), (204, 66, 62)),
    },
    "shadow": {
        "marble": (42, 38, 54), "marble_hi": (92, 80, 118), "marble_lo": (16, 13, 24), "cloud": (28, 23, 40), "vein": (98, 62, 148),
        "gold": (88, 50, 130), "gold_hi": (182, 128, 236), "gold_lo": (34, 16, 56), "line": (8, 5, 14),
        "metal": (28, 24, 36), "metal_hi": (62, 52, 80), "metal_lo": (8, 6, 12),
        "cyan": (166, 80, 250), "cyan_hi": (236, 208, 255), "cyan_lo": (74, 26, 132), "void": (6, 3, 12),
        "blade": (66, 42, 104), "blade_hi": (128, 84, 186), "blade_lo": (32, 18, 54),
        "cloth": ((12, 10, 18), (34, 29, 46), (62, 52, 82)), "red": ((22, 8, 36), (58, 22, 88), (96, 44, 140)),
    },
}
for _pal in PAL.values():
    for _name in ("cloth", "red"):
        for _step, _color in zip(("lo", "mid", "hi"), _pal[_name]):
            _pal[f"{_name}_{_step}"] = _color
# Материалы для голосования: ступени палитры и вес выборки (тонкие линии важнее фона)
FAMILIES = (
    (("marble_lo", "cloud", "marble", "marble_hi"), 1.0),
    (("gold_lo", "gold", "gold_hi"), 1.35),
    (("metal_lo", "metal", "metal_hi"), 1.0),
    (("line",), 0.35),
    (("void",), 1.0),
    (("blade_lo", "blade", "blade_hi"), 1.0),
    (("cloth_lo", "cloth_mid", "cloth_hi"), 1.0),
    (("red_lo", "red_mid", "red_hi"), 1.0),
    (("cyan_lo", "cyan", "cyan_hi"), 1.0),  # свечение — всегда последним
)
LIT_WEIGHT = 1.9  # светящаяся выборка
STEPS = 6         # ступеней цвета у материала
SHADE = {"up": 1.06, "down": 0.66, "north": 1.0, "south": 0.88, "east": 0.94, "west": 0.94}


class Face:
    """Холст грани w × h пикселей модели."""

    def __init__(self, w, h, pal, rnd):
        self.w, self.h, self.pal, self.rnd = w, h, pal, rnd
        self.W, self.H = w * K, h * K
        self.x, self.y = np.meshgrid((np.arange(self.W) + 0.5) / K, (np.arange(self.H) + 0.5) / K)
        self.col = np.zeros((self.H, self.W, 3), float)
        self.lit = np.zeros((self.H, self.W), bool)
        self.alpha = np.ones((self.H, self.W), bool)

    # --- маски ---
    def poly(self, pts):
        im = Image.new("1", (self.W, self.H))
        ImageDraw.Draw(im).polygon([(x * K, y * K) for x, y in pts], fill=1)
        return np.array(im, bool)

    def dist(self, pts):
        """Расстояние до ломаной."""
        d = np.full(self.x.shape, 1e9)
        for (ax, ay), (bx, by) in zip(pts, pts[1:]):
            vx, vy = bx - ax, by - ay
            t = np.clip(((self.x - ax) * vx + (self.y - ay) * vy) / max(1e-9, vx * vx + vy * vy), 0, 1)
            d = np.minimum(d, np.hypot(self.x - ax - t * vx, self.y - ay - t * vy))
        return d

    def edge(self):
        return np.minimum(np.minimum(self.x, self.w - self.x), np.minimum(self.y, self.h - self.y))

    # --- цвет ---
    def put(self, mask, color, lit=False):
        self.col[mask] = color[mask] if isinstance(color, np.ndarray) and color.ndim == 3 else color
        self.lit[mask] = lit

    def blend(self, amount, color):
        a = np.clip(amount, 0, 1)[..., None]
        self.col = self.col * (1 - a) + np.array(color, float) * a

    def noise(self, step):
        """Плавный шум с ячейкой step пикселей модели, −1…1."""
        gw, gh = int(self.w / step) + 3, int(self.h / step) + 3
        g = np.array([[self.rnd.uniform(-1, 1) for _ in range(gw)] for _ in range(gh)])
        fx, fy = self.x / step, self.y / step
        ix, iy = fx.astype(int), fy.astype(int)
        tx, ty = fx - ix, fy - iy
        tx, ty = tx * tx * (3 - 2 * tx), ty * ty * (3 - 2 * ty)
        return (g[iy, ix] * (1 - tx) + g[iy, ix + 1] * tx) * (1 - ty) + (g[iy + 1, ix] * (1 - tx) + g[iy + 1, ix + 1] * tx) * ty

    # --- материалы ---
    def marble(self, veins=1.0):
        p, r = self.pal, self.rnd
        self.col[:] = p["marble"]
        self.blend(0.35 + 0.35 * self.noise(3.1) + 0.2 * self.noise(1.3), p["cloud"])
        self.blend(0.28 * np.clip(self.y / self.h - 0.35, 0, 1), p["marble_lo"])
        for _ in range(max(1, round(self.w * self.h / 13 * veins))):
            x, y, a = r.uniform(0, self.w), r.uniform(-0.3, self.h * 0.7), r.choice((0.9, 1.2, 1.9, 2.3))
            pts = [(x, y)]
            for _ in range(r.randint(4, 8)):
                a += r.uniform(-0.6, 0.6)
                x, y = x + math.cos(a) * 0.65, y + math.sin(a) * 0.65
                pts.append((x, y))
            d = self.dist(pts)
            self.blend(0.30 * np.exp(-d / 0.28), p["vein"])
            self.blend(np.where(d < 0.075, 0.75, 0), p["vein"])
            k = r.randrange(1, len(pts) - 1)
            b = a + r.choice((-1, 1)) * 1.1
            bd = self.dist([pts[k], (pts[k][0] + math.cos(b) * 1.0, pts[k][1] + math.sin(b) * 1.0)])
            self.blend(np.where(bd < 0.05, 0.6, 0), p["vein"])

    def bevel(self, t=0.26):
        """Фаска плиты: свет сверху и слева, тень снизу и справа, затемнение к краям."""
        p = self.pal
        self.blend(0.16 * np.exp(-self.edge() / 0.6), p["marble_lo"])
        self.blend(np.where((self.y < t) & (self.y <= self.x) & (self.y <= self.w - self.x), 0.85, 0), p["marble_hi"])
        self.blend(np.where((self.x < t * 0.8) & (self.x < self.y) & (self.x < self.h - self.y), 0.5, 0), p["marble_hi"])
        self.blend(np.where((self.h - self.y < t) | (self.w - self.x < t * 0.8), 0.6, 0), p["marble_lo"])

    def gold_ramp(self, t):
        """Выпуклая полоса: t = 0…1 поперёк, блик на трети."""
        p = self.pal
        lo, mid, hi = (np.array(p[k], float) for k in ("gold_lo", "gold", "gold_hi"))
        t = np.clip(t, 0, 1)[..., None]
        up = mid + (hi - mid) * np.clip(1 - np.abs(t - 0.3) / 0.28, 0, 1)
        return up + (lo - up) * np.clip((t - 0.6) / 0.4, 0, 1) * 0.85

    def band(self, pts, width=0.62, seam=0.16):
        """Золотая окантовка вдоль ломаной с тёмным швом по обе стороны."""
        d = self.dist(pts)
        self.put(d < width / 2 + seam, self.pal["line"])
        # Свет сверху: половина полосы над осью ярче
        side = np.zeros_like(d)
        best = np.full_like(d, 1e9)
        for (ax, ay), (bx, by) in zip(pts, pts[1:]):
            dd = self.dist([(ax, ay), (bx, by)])
            nx, ny = -(by - ay), bx - ax
            if ny < 0 or (ny == 0 and nx < 0):
                nx, ny = -nx, -ny
            s = ((self.x - ax) * nx + (self.y - ay) * ny) / max(1e-9, math.hypot(nx, ny))
            side = np.where(dd < best, s, side)
            best = np.minimum(best, dd)
        self.put(d < width / 2, self.gold_ramp(side / width + 0.5))

    def frame(self, t=0.55):
        """Окантовка по контуру грани."""
        e = self.edge()
        self.put(e < t + 0.16, self.pal["line"])
        top = np.minimum(self.y, self.x) <= np.minimum(self.h - self.y, self.w - self.x)
        self.put(e < t, self.gold_ramp(np.where(top, e / t, 1 - e / t * 0.75)))

    def circuit(self, pts, width=0.3, nodes=()):
        """Энергоканал: тёмная канавка, голубая нить с белым сердечником, отсвет на мраморе."""
        p, d = self.pal, self.dist(pts)
        self.blend(0.30 * np.exp(-np.clip(d - width / 2, 0, None) / 0.35), p["cyan"])
        self.put(d < width / 2 + 0.13, p["cyan_lo"])
        self.put(d < width / 2, p["cyan"], True)
        self.put(d < width / 6, p["cyan_hi"], True)
        for nx, ny in nodes:
            r = np.hypot(self.x - nx, self.y - ny)
            self.put(r < 0.42, p["cyan_lo"])
            self.put(r < 0.32, p["cyan"], True)
            self.put(r < 0.17, p["cyan_hi"], True)

    def groove(self, pts, width=0.15):
        d = self.dist(pts)
        self.blend(np.where(d < width / 2 + 0.12, 0.5, 0), self.pal["marble_hi"])
        self.put(d < width / 2, self.pal["line"])

    def gold(self):
        """Литая деталь: блик сверху, полированная середина, тёмная кромка."""
        p = self.pal
        self.col[:] = self.gold_ramp(0.18 + 0.72 * self.y / self.h + 0.05 * self.noise(0.9))
        self.put(self.edge() < 0.14, p["line"])
        e = self.edge()
        self.blend(np.where((e >= 0.14) & (e < 0.32) & ((self.y < 0.33) | (self.x < 0.33)), 0.8, 0), p["gold_hi"])

    def disc(self, cx, cy, r, bolts=6):
        """Сустав: обод, утопленное кольцо, болты, выпуклая середина."""
        p = self.pal
        dx, dy = self.x - cx, self.y - cy
        d, light = np.hypot(dx, dy), 0.5 + 0.5 * (dx * 0.55 + dy * 0.84) / np.maximum(np.hypot(dx, dy), 1e-6)
        self.put(d < r, p["line"])
        self.put(d < r * 0.93, self.gold_ramp(0.15 + 0.7 * light))
        self.put(d < r * 0.68, p["line"])
        self.put(d < r * 0.62, self.gold_ramp(0.95 - 0.5 * light))
        for i in range(bolts):
            a = math.tau * i / bolts + 0.3
            b = np.hypot(self.x - cx - math.cos(a) * r * 0.8, self.y - cy - math.sin(a) * r * 0.8)
            self.put(b < r * 0.09, p["gold_lo"])
        self.put(d < r * 0.40, p["line"])
        self.put(d < r * 0.34, self.gold_ramp(0.1 + 0.8 * light))
        self.put(np.hypot(dx + r * 0.1, dy + r * 0.12) < r * 0.1, p["gold_hi"])

    def metal(self, ribs=0.7, vertical=False):
        """Механика под пластинами: рёбра гофры."""
        p = self.pal
        t = ((self.x if vertical else self.y) / ribs) % 1
        lo, mid, hi = (np.array(p[k], float) for k in ("metal_lo", "metal", "metal_hi"))
        w = np.clip(1 - np.abs(t - 0.35) / 0.35, 0, 1)[..., None]
        self.col[:] = lo + (mid - lo) * w + (hi - mid) * np.clip(w - 0.7, 0, 1) * 2.2
        cx = np.abs(self.x / self.w - 0.5) * 2
        self.blend(0.55 * cx ** 3, p["metal_lo"])

    def rod(self, x, width=0.5):
        """Вертикальная золотая тяга поверх механики."""
        d = np.abs(self.x - x)
        self.put(d < width / 2 + 0.12, self.pal["line"])
        self.put(d < width / 2, self.gold_ramp((self.x - x) / width + 0.5))

    # --- в пиксели текстуры ---
    def result(self, shade):
        """Сведение к пикселям текстуры: материал — голосованием, цвет — средний по материалу, ступенями."""
        p, count = self.pal, len(FAMILIES)
        keys = [(i, np.array(p[k], float)) for i, (names, _) in enumerate(FAMILIES) for k in names]
        far = np.stack([((self.col - c) ** 2).sum(-1) for _, c in keys])
        family = np.array([i for i, _ in keys])[far.argmin(0)]
        family[self.lit] = count - 1
        weight = np.array([w for _, w in FAMILIES])[family]
        weight[self.lit] = LIT_WEIGHT
        weight *= self.alpha

        def cells(m):
            return m.reshape(self.h * SCALE, SS, self.w * SCALE, SS, -1).sum(axis=(1, 3))

        votes = np.concatenate([cells(np.where(family == i, weight, 0)) for i in range(count)], axis=-1)
        best = votes.argmax(-1)
        rgb = np.zeros(best.shape + (3,))
        for i, (names, _) in enumerate(FAMILIES):
            mask = (family == i) & self.alpha
            mean = cells(self.col * mask[..., None]) / np.maximum(cells(mask.astype(float)), 1e-6)
            rgb = np.where((best == i)[..., None], self.ramp(mean, [np.array(p[k], float) for k in names]), rgb)
        glow = (best == count - 1) & (cells(self.lit.astype(float))[..., 0] > 0)
        cover = cells(self.alpha.astype(float))[..., 0] / (SS * SS)
        rgb = np.where(glow[..., None], rgb, rgb * shade)
        return np.clip(rgb, 0, 255).astype(np.uint8), cover >= 0.5, glow

    @staticmethod
    def ramp(rgb, stops):
        """Ближайшая ступень палитры материала по яркости."""
        if len(stops) == 1:
            return np.broadcast_to(stops[0], rgb.shape)
        light = np.array([c.sum() for c in stops])
        order = light.argsort()
        light, stops = light[order], np.array(stops)[order]
        t = np.clip((rgb.sum(-1) - light[0]) / (light[-1] - light[0]), 0, 1)
        t = np.round(t * (STEPS - 1)) / (STEPS - 1) * (light[-1] - light[0]) + light[0]
        return np.stack([np.interp(t, light, stops[:, k]) for k in range(3)], axis=-1)


SIDES = ("north", "south", "east", "west")


def design(f, face, mat):
    """Рисунок грани по материалу и имени детали."""
    parts = mat.split("+")
    base = parts[0]
    name = next((p[1:] for p in parts if p.startswith("@")), "")
    w, h, side = f.w, f.h, face in SIDES
    p = f.pal
    if base == "gold":
        f.gold()
        if name == "disc" and w >= 3 and h >= 3:
            f.disc(w / 2, h / 2, min(w, h) / 2 - 0.12)
        elif name == "sun":
            sun(f, face)
        elif name == "emblem" and w >= 3 and h >= 3:
            f.frame(0.4)
            f.disc(w / 2, h / 2, min(w, h) / 2 - 0.5, 8)
            f.put(np.hypot(f.x - w / 2, f.y - h / 2) < min(w, h) * 0.13, p["cyan"], True)
        elif name == "rack" and w >= 3 and h >= 3:
            # Кожух поршней: щели со светом в золотой раме
            for i in range(int(w // 2)):
                x = 1 + (i + 0.5) * (w - 2) / (w // 2)
                f.put((np.abs(f.x - x) < 0.5) & (f.edge() > 1.1), p["void"])
                f.put((np.abs(f.x - x) < 0.16) & (f.edge() > 1.6), p["cyan"], True)
        elif name == "elbow" and side:
            f.metal(0.6, True)
            f.band([(0, 0.32), (w, 0.32)], 0.5)
            f.band([(0, h - 0.32), (w, h - 0.32)], 0.5)
            f.disc(w / 2, h / 2, 0.92, 5)
        elif name == "guard" and face in ("north", "south"):
            f.put(f.poly([(0.5, 0), (1.5, 0), (1.75, h * 0.42), (1.5, h), (0.5, h), (0.25, h * 0.42)]) & (f.edge() > 0.2), f.gold_ramp(np.abs(f.x - 1) / 1.1))
        elif name == "crest":
            t = f.x / w if w <= h else f.y / h
            f.col[:] = f.gold_ramp(np.abs(t - 0.5) * 1.7)
        return
    if base == "energy":
        d = np.maximum(np.abs(f.x - w / 2), np.abs(f.y - h / 2)) / (min(w, h) / 2)
        f.col[:] = p["cyan"]
        f.lit[:] = True
        f.put(d > 0.78, p["cyan_lo"])
        f.put(np.abs(f.x - w / 2) + np.abs(f.y - h / 2) < min(w, h) * 0.36, p["cyan_hi"], True)
        return
    if base == "blade":
        blade(f, face)
        return
    if base == "steel":
        steel(f, face)
        return
    if base == "cyan":
        cell(f, face)
        return
    if base in ("cloth", "red"):
        cloth(f, face, base, name)
        return
    if base == "dark":
        base = "joint"
    if base == "joint":
        f.metal()
        if name == "spine" and side:
            for x in ([0.7, w - 0.7] if w > 3 else [w / 2]):
                f.rod(x)
            if w > 3:
                for i in range(3):
                    y = 0.8 + i * 1.2
                    f.put((np.abs(f.x - w / 2) < 0.75) & (np.abs(f.y - y) < 0.3), p["void"])
                    f.put((np.abs(f.x - w / 2) < 0.55) & (np.abs(f.y - y) < 0.13), p["cyan"], True)
        elif name == "back" and face == "south":
            back(f)
        elif name == "hand" and side:
            # Кулак: мраморные костяшки поверх тёмной перчатки
            for i in range(4):
                x0 = i * w / 4
                k = (f.x > x0 + 0.1) & (f.x < x0 + w / 4 - 0.1) & (f.y < h * 0.62) & (f.y > 0.12)
                f.put(k, p["marble"])
                f.blend(np.where(k & (f.y < 0.35), 0.9, 0), p["marble_hi"])
                f.blend(np.where(k & (f.y > h * 0.45), 0.6, 0), p["marble_lo"])
        elif name == "vent" and side and w >= 3:
            for i in range(int(h) - 1):
                f.put((np.abs(f.x - w / 2) < w * 0.38) & (np.abs(f.y - 1 - i) < 0.2), p["cyan"], True)
            f.frame(0.45)
        elif name == "neck":
            f.metal(0.5)
        return
    # ===== Мрамор =====
    f.marble()
    f.bevel()
    if not name:
        plate(f, face, "gold" in parts[1:], "cyan" in parts[1:])
        return
    if name == "visor":
        visor(f, face)
        return
    if name == "shield":
        shield(f, face)
        return
    if name == "hull":
        hull(f, face)
        return
    if name == "breast":
        breast(f, face)
        return
    if name == "helmet":
        helmet(f, face)
    elif name == "chest":
        chest(f, face)
    elif name == "belly" and side:
        f.band([(0, h - 0.3), (w, h - 0.3)], 0.55)
        if face == "north":
            f.groove([(w * 0.32, 0), (w * 0.38, h)])
            f.groove([(w * 0.68, 0), (w * 0.62, h)])
            f.circuit([(1.2, 0), (1.2, 0.9), (1.9, 1.6), (1.9, h - 0.65)], 0.26)
            f.circuit([(w - 1.2, 0), (w - 1.2, 0.9), (w - 1.9, 1.6), (w - 1.9, h - 0.65)], 0.26)
        else:
            f.circuit([(0, 0.9), (w * 0.4, 0.9), (w * 0.4 + 0.9, 1.8), (w, 1.8)], 0.26)
    elif name == "pelvis":
        if side:
            f.band([(0, 0.3), (w, 0.3)], 0.55)
            if face == "north":
                f.band([(0.3, h), (w * 0.28, h - 1.3), (w * 0.72, h - 1.3), (w - 0.3, h)], 0.5)
            else:
                f.band([(0, h - 0.3), (w, h - 0.3)], 0.5)
        else:
            f.frame()
    elif name == "tasset":
        if face in ("north", "south"):
            f.alpha &= f.poly([(0, 0), (w, 0), (w, h - 1.1), (w / 2 + 0.35, h), (w / 2 - 0.35, h), (0, h - 1.1)])
            f.band([(0.27, 0), (0.27, h - 1.2), (w / 2, h - 0.3), (w - 0.27, h - 1.2), (w - 0.27, 0)], 0.5)
            f.groove([(w / 2, 0.7), (w / 2, h - 1.6)])
        else:
            f.alpha &= f.y < h - 1.1
    elif name == "pauldron":
        pauldron(f, face)
    elif name == "lame" and side:
        # Нижние пластины наплечника: две внахлёст
        for y in (1.35, h - 0.28):
            f.band([(0, y), (w, y)], 0.42)
        f.blend(np.where((f.y > 1.7) & (f.y < 2.0), 0.5, 0), p["marble_lo"])
    elif name == "upperarm" and side:
        f.circuit([(w / 2 - 0.55, 0), (w / 2 - 0.55, 1.5), (w / 2 + 0.35, 2.4), (w / 2 + 0.35, h)], 0.3)
        f.groove([(0.5, 0), (0.5, h)])
    elif name == "bracer":
        if side:
            f.band([(0, 0.3), (w, 0.3)], 0.55)
            f.band([(0, h - 0.3), (w, h - 0.3)], 0.55)
            f.circuit([(w / 2, 0.65), (w / 2, 1.5), (w / 2 + 1.0, 2.3), (w / 2 + 1.0, h - 0.65)], 0.3, [(w / 2, 1.45)])
            f.circuit([(w / 2, 1.45), (w / 2 - 1.1, 2.2), (w / 2 - 1.1, h - 1.1)], 0.22)
        else:
            f.frame()
    elif name == "thigh" and side:
        if face == "south":
            f.groove([(w / 2, 0), (w / 2, h)])
            f.groove([(0, h * 0.55), (w, h * 0.55)])
        else:
            f.circuit([(w * 0.62, 0), (w * 0.62, 1.8), (w * 0.35, 2.9), (w * 0.35, h)], 0.3, [(w * 0.62, 1.7)])
            f.groove([(w - 0.42, 0), (w - 0.42, h)])
    elif name == "greave":
        if side:
            f.band([(0, 0.3), (w, 0.3)], 0.55)
            f.band([(0, h - 0.3), (w, h - 0.3)], 0.6)
            if face == "north":
                # Ребро поножи и клиновидная вставка
                f.blend(np.where((f.x > w / 2) & (f.y > 0.7) & (f.y < h - 0.7), 0.22, 0), p["marble_lo"])
                f.band([(0.5, 0.6), (w / 2, 2.0), (w - 0.5, 0.6)], 0.42)
                f.groove([(w / 2, 2.4), (w / 2, h - 0.75)], 0.12)
                f.circuit([(1.1, 2.0), (1.1, h - 1.2)], 0.22)
                f.circuit([(w - 1.1, 2.0), (w - 1.1, h - 1.2)], 0.22)
            elif face == "south":
                f.put((np.abs(f.x - w / 2) < 1.1) & (f.y > 1.0) & (f.y < h - 1.0), p["void"])
                for x in (w / 2 - 0.55, w / 2 + 0.55):
                    k = (f.y > 1.0) & (f.y < h - 1.0) & (np.abs(f.x - x) < 0.3)
                    f.put(k, f.gold_ramp((f.x - x) / 0.6 + 0.5))
            else:
                f.circuit([(w / 2, 0.65), (w / 2, 2.2), (w / 2 - 0.9, 3.2), (w / 2 - 0.9, h - 0.65)], 0.28, [(w / 2, 2.1)])
        else:
            f.frame()
    elif name == "foot":
        if face == "up":
            for y in (h * 0.42, h * 0.7):
                f.band([(0, y), (w, y)], 0.36)
        elif side:
            f.band([(0, h - 0.24), (w, h - 0.24)], 0.45)


def plate(f, face, trim, wired):
    """Пластина без своего рисунка: окантовка и каналы — по размеру грани, чтобы узор не повторялся на всех деталях."""
    w, h, r = f.w, f.h, f.rnd
    big = min(w, h)
    side = face in SIDES
    if trim and big >= 2:
        if side and h >= 3:
            t = 0.5 if big < 6 else 0.75
            f.band([(0, t / 2 + 0.05), (w, t / 2 + 0.05)], t)
            f.band([(0, h - t / 2 - 0.05), (w, h - t / 2 - 0.05)], t)
        else:
            f.frame(0.45 if big < 6 else 0.7)
        if side and big >= 5:
            # Ромб в середине крупной пластины
            cx, cy, k = w / 2, h / 2, min(big * 0.24, 2.2)
            f.put(f.poly([(cx - k - 0.2, cy), (cx, cy - k * 1.35 - 0.2), (cx + k + 0.2, cy), (cx, cy + k * 1.35 + 0.2)]), f.pal["line"])
            f.put(f.poly([(cx - k, cy), (cx, cy - k * 1.35), (cx + k, cy), (cx, cy + k * 1.35)]), f.gold_ramp(np.abs(f.x - cx) / (k * 1.2)))
            f.put(f.poly([(cx - k * 0.4, cy), (cx, cy - k * 0.6), (cx + k * 0.4, cy), (cx, cy + k * 0.6)]), f.pal["cyan"], True)
        elif not side and big >= 5:
            half_sun(f, w / 2, h / 2, big * 0.2, full=True)
    if wired and side and w >= 3 and h >= 3:
        a, s = w * r.choice((0.28, 0.36)), r.choice((-1, 1))
        x0, x1 = (a, w - a) if s > 0 else (w - a, a)
        k = min(abs(x1 - x0), h * 0.3)
        y = h * 0.34
        top = 0.65 if trim else 0
        f.circuit([(x0, top), (x0, y), (x0 + s * k, y + k), (x0 + s * k, h - top)], 0.28 if big < 6 else 0.4, [(x0, y)])
        if big >= 6:
            f.circuit([(x0, y), (x0 - s * a * 0.55, y + a * 0.55), (x0 - s * a * 0.55, h - 1.2)], 0.24)
    if not trim and not wired and side and h >= 4 and w >= 3:
        # Стык двух пластин
        f.groove([(0, h * 0.62), (w * 0.35, h * 0.62), (w * 0.5, h * 0.62 - min(1, h * 0.12)), (w, h * 0.62 - min(1, h * 0.12))], 0.13)


def visor(f, face):
    """Шлем с прорезью: брови к переносице, щёки, обод снизу; размеры — от размеров грани."""
    w, h, p = f.w, f.h, f.pal
    c = w / 2
    if face == "north":
        y = h * 0.42
        f.band([(0, y - 0.45), (c, y + 0.3), (w, y - 0.45)], 0.42)
        f.put(f.poly([(0, y - 0.2), (c, y + 0.55), (w, y - 0.2), (w, y + 1.1), (c, y + 1.85), (0, y + 1.1)]), p["void"])
        f.put(f.poly([(0.3, y + 0.25), (c, y + 0.95), (w - 0.3, y + 0.25), (w - 0.3, y + 0.75), (c, y + 1.45), (0.3, y + 0.75)]), p["cyan"], True)
        f.put(f.poly([(0.8, y + 0.52), (c, y + 1.08), (w - 0.8, y + 0.52), (w - 0.8, y + 0.62), (c, y + 1.28), (0.8, y + 0.62)]), p["cyan_hi"], True)
        for s in (-1, 1):
            f.groove([(c + s * w * 0.14, y + 2.0), (c + s * w * 0.26, h)], 0.12)
        for i in range(3):
            yy = y + 2.4 + i * 0.62
            if yy < h - 0.6:
                f.put((np.abs(f.x - c) < 0.75) & (np.abs(f.y - yy) < 0.14), p["void"])
        f.groove([(c, 0), (c, y - 0.3)], 0.13)
    elif face in ("east", "west"):
        s, front = (1, 0) if face == "east" else (-1, w)
        y = h * 0.42
        f.band([(front, y - 0.45), (front + s * w * 0.3, y - 0.7)], 0.42)
        f.put(f.poly([(front, y - 0.2), (front + s * w * 0.26, y - 0.3), (front + s * w * 0.2, y + 0.8), (front, y + 1.1)]), p["void"])
        f.put(f.poly([(front, y + 0.25), (front + s * w * 0.18, y + 0.15), (front + s * w * 0.14, y + 0.55), (front, y + 0.75)]), p["cyan"], True)
        f.disc(c + s * w * 0.08, h * 0.55, min(w, h) * 0.24, 8)
        f.band([(front + s * w * 0.35, h - 0.28), (front + s * w, h - 0.28)], 0.45)
    elif face == "south":
        for k in (0.28, 0.72):
            f.groove([(w * k, 0), (w * k, h)], 0.13)
        f.band([(0, h - 0.28), (w, h - 0.28)], 0.45)
    elif face == "up":
        for k in (0.28, 0.72):
            f.groove([(w * k, 0), (w * k, h)], 0.13)


def breast(f, face):
    """Кираса любого размера: окантовка ворота и низа клином, каналы от плеч к середине, на спине — радиатор."""
    w, h, p = f.w, f.h, f.pal
    c, t = w / 2, 0.55 if w < 12 else 0.8
    if face == "north":
        f.band([(w * 0.14, 0), (w * 0.3, h * 0.13), (w * 0.7, h * 0.13), (w * 0.86, 0)], t)
        f.band([(0, h - h * 0.14), (w * 0.26, h - t / 2 - 0.05), (w * 0.74, h - t / 2 - 0.05), (w, h - h * 0.14)], t)
        for s in (-1, 1):
            f.circuit([(c + s * w * 0.44, h * 0.06), (c + s * w * 0.44, h * 0.24), (c + s * w * 0.35, h * 0.24 + w * 0.09), (c + s * w * 0.2, h * 0.24 + w * 0.09)],
                      t * 0.5, [(c + s * w * 0.35, h * 0.24 + w * 0.09)])
            f.circuit([(c + s * w * 0.5, h * 0.55), (c + s * w * 0.38, h * 0.55), (c + s * w * 0.27, h * 0.55 + w * 0.11), (c + s * w * 0.27, h * 0.86)], t * 0.42)
            f.groove([(c + s * w * 0.46, h * 0.64), (c + s * w * 0.36, h * 0.86)], 0.14)
        f.groove([(c, h * 0.62), (c, h * 0.9)], 0.14)
    elif face == "south":
        f.band([(0, t / 2), (w, t / 2)], t)
        f.band([(0, h - t / 2), (w, h - t / 2)], t)
        n = max(3, int(h * 0.5))
        for i in range(n):
            y = h * 0.2 + i * (h * 0.62) / (n - 1)
            for s in (-1, 1):
                x = c + s * w * 0.19
                f.put((np.abs(f.x - x) < w * 0.13) & (np.abs(f.y - y) < 0.36), p["void"])
                f.put((np.abs(f.x - x) < w * 0.11) & (np.abs(f.y - y - 0.08) < 0.12), p["cyan"], True)
        f.rod(c, t)
        for k in (0.1, 0.9):
            f.groove([(w * k, t + 0.1), (w * k, h - t - 0.1)], 0.14)
    elif face in ("east", "west"):
        f.band([(0, h - t / 2), (w, h - t / 2)], t)
        f.circuit([(0, h * 0.5), (w * 0.35, h * 0.5), (w * 0.62, h * 0.5 + w * 0.2), (w, h * 0.5 + w * 0.2)], t * 0.45, [(w * 0.35, h * 0.5)])
        f.groove([(c, 0), (c, h * 0.38)], 0.13)
    elif face == "up":
        f.frame(t * 0.85)


def shield(f, face):
    """Щит и лоб тарана: двойная рама, солнце Цитадели, каналы к углам."""
    w, h, p = f.w, f.h, f.pal
    if min(w, h) < 5:
        f.frame(0.45)
        return
    r = min(w, h) * 0.2
    c, m = w / 2, h / 2
    for sx in (-1, 1):
        for sy in (-1, 1):
            f.circuit([(c + sx * r * 1.3, m + sy * r * 1.3), (c + sx * (w / 2 - 2.0), m + sy * (r * 1.3 + w / 2 - 2.0 - r * 1.3)), (c + sx * (w / 2 - 2.0), m + sy * (h / 2 - 1.6))], 0.36)
        f.groove([(c + sx * (w / 2 - 1.3), 1.2), (c + sx * (w / 2 - 1.3), h - 1.2)], 0.14)
    f.groove([(c, 1.0), (c, m - r * 1.9)], 0.16)
    f.groove([(c, m + r * 1.9), (c, h - 1.0)], 0.16)
    half_sun(f, c, m, r, full=True)
    f.frame(0.85)


def hull(f, face):
    """Корпус тарана: крупные плиты со швами и заклёпками, силовой канал вдоль борта."""
    w, h, p = f.w, f.h, f.pal
    if face == "down":
        return
    f.frame(0.75)
    for i in range(1, 3):
        f.groove([(w * i / 3, 0.9), (w * i / 3, h - 0.9)], 0.16)
    if face in SIDES:
        y = h * 0.3
        f.circuit([(0.8, y), (w * 0.28, y), (w * 0.28 + h * 0.3, y + h * 0.3), (w * 0.72 - h * 0.3, y + h * 0.3), (w * 0.72, y), (w - 0.8, y)], 0.42,
                  [(w * 0.28, y), (w * 0.72, y)])
    for i in range(3):
        for sx in (-1, 1):
            for sy in (0, 1):
                bx, by = w * (i + 0.5) / 3 + sx * w * 0.12, 1.45 if sy == 0 else h - 1.45
                d = np.hypot(f.x - bx, f.y - by)
                f.put(d < 0.34, p["line"])
                f.put(d < 0.24, p["gold_hi"])


def steel(f, face):
    """Оружейная сталь: полированный скос, дол вдоль длинной стороны, кромка светится."""
    w, h, p = f.w, f.h, f.pal
    t, n = (f.y / h, h) if w >= h else (f.x / w, w)
    f.col[:] = p["blade"]
    f.blend(0.3 + 0.35 * f.noise(1.6), p["blade_lo"])
    f.blend(np.where(t < 0.5, 0.55, 0), p["blade_hi"])
    if n >= 3:
        f.put(np.abs(t - 0.45) < 0.3 / n, p["blade_lo"])
        f.put(np.abs(t - 0.45) < 0.12 / n, p["cyan"], True)
    f.put(f.edge() < 0.14, p["line"])
    if n >= 2:
        f.put(t > 1 - 0.55 / n, p["cyan"], True)
        f.put(t > 1 - 0.22 / n, p["cyan_hi"], True)


def cell(f, face):
    """Светящийся элемент: линза у квадратного, трубка у длинного."""
    w, h, p = f.w, f.h, f.pal
    f.col[:] = p["cyan"]
    f.lit[:] = True
    if max(w, h) >= 2 * min(w, h):
        t = np.abs((f.y / h if w >= h else f.x / w) - 0.5) * 2
        f.put(t > 0.72, p["cyan_lo"], True)
        f.put(t < 0.34, p["cyan_hi"], True)
        along, n = (f.x, w) if w >= h else (f.y, h)
        f.put((along % 4 < 0.3) & (n > 6), p["gold"])
        return
    d = np.hypot(f.x - w / 2, f.y - h / 2) / (min(w, h) / 2)
    f.put(d > 1.0, p["gold_lo"])
    f.put((d > 0.8) & (d <= 1.0), p["cyan_lo"], True)
    f.put(d < 0.45, p["cyan_hi"], True)
    if min(w, h) >= 4:
        f.put((d > 0.56) & (d < 0.63), p["cyan_lo"], True)


def cloth(f, face, kind, name):
    """Ткань: складки, золотая кайма, у знамени и плаща — солнце Цитадели."""
    w, h, p = f.w, f.h, f.pal
    lo, mid, hi = (np.array(c, float) for c in p[kind])
    wave = np.sin(f.x * 2.1 + 0.8 * np.sin(f.y * 0.35 + 1.3)) * 0.5 + 0.5
    if face not in ("north", "south"):
        wave[:] = 0.4
    wave = np.clip(wave + 0.12 * f.noise(0.8), 0, 1)[..., None]
    f.col[:] = lo + (mid - lo) * np.clip(wave * 1.6, 0, 1) + (hi - mid) * np.clip(wave - 0.6, 0, 1)
    f.blend(0.35 * f.y / h, lo)
    if face not in ("north", "south") or w < 3:
        return
    e = 0.7 if w > 6 else 0.5
    f.band([(e / 2 + 0.1, 0), (e / 2 + 0.1, h - e / 2 - 0.1), (w - e / 2 - 0.1, h - e / 2 - 0.1), (w - e / 2 - 0.1, 0)], e)
    if h >= 12 and w >= 8:
        half_sun(f, w / 2, h * 0.36, w * 0.17, full=True)
        for s in (-1, 1):
            f.band([(w / 2 + s * w * 0.3, h * 0.62), (w / 2, h * 0.7)], 0.4)
            f.band([(w / 2 + s * w * 0.3, h * 0.72), (w / 2, h * 0.8)], 0.4)


def helmet(f, face):
    w, h, p = f.w, f.h, f.pal
    if face == "north":
        # Лицевая пластина: Т-образная прорезь с опущенными к переносице бровями, как на крупном плане референса
        brow = f.poly([(0, 2.35), (w / 2, 3.15), (w, 2.35), (w, 3.75), (w / 2 + 1.0, 4.35), (w / 2 + 0.62, h - 0.5), (w / 2 - 0.62, h - 0.5),
                       (w / 2 - 1.0, 4.35), (0, 3.75)])
        f.band([(0, 2.15), (w / 2, 2.95), (w, 2.15)], 0.42)
        f.put(brow, p["void"])
        glow = f.poly([(0.25, 2.85), (w / 2, 3.55), (w - 0.25, 2.85), (w - 0.25, 3.4), (w / 2 + 0.8, 4.0), (w / 2 + 0.34, h - 0.95), (w / 2 - 0.34, h - 0.95),
                       (w / 2 - 0.8, 4.0), (0.25, 3.4)])
        f.put(glow, p["cyan"], True)
        core = f.poly([(0.7, 3.12), (w / 2, 3.68), (w - 0.7, 3.12), (w - 0.7, 3.24), (w / 2 + 0.5, 3.92), (w / 2 + 0.12, h - 1.5), (w / 2 - 0.12, h - 1.5),
                       (w / 2 - 0.5, 3.92), (0.7, 3.24)])
        f.put(core, p["cyan_hi"], True)
        # Щёки: скос и шов
        for s in (-1, 1):
            cx = w / 2 + s
            f.groove([(cx + s * 0.05, 4.6), (cx + s * 0.55, h)], 0.12)
            f.groove([(w / 2 + s * w / 2, 5.0), (w / 2 + s * 1.75, 5.5), (w / 2 + s * 1.75, h)], 0.12)
        # Лоб: золотой ромб под гребнем
        f.put(f.poly([(w / 2 - 0.95, 1.1), (w / 2, 0), (w / 2 + 0.95, 1.1), (w / 2, 2.6)]), p["line"])
        f.put(f.poly([(w / 2 - 0.75, 1.1), (w / 2, 0.15), (w / 2 + 0.75, 1.1), (w / 2, 2.35)]), f.gold_ramp(np.abs(f.x - w / 2) / 1.0))
    elif face in ("east", "west"):
        front = 0 if face == "east" else w  # к лицу
        s = 1 if front == 0 else -1
        f.band([(front, 2.15), (front + s * 1.3, 1.95)], 0.42)
        f.put(f.poly([(front, 2.4), (front + s * 1.5, 2.6), (front + s * 1.2, 3.5), (front, 3.75)]), p["void"])
        f.put(f.poly([(front, 2.85), (front + s * 1.1, 2.85), (front + s * 0.9, 3.2), (front, 3.4)]), p["cyan"], True)
        f.groove([(front + s * 1.5, 0), (front + s * 1.5, 1.7)], 0.12)
        f.groove([(front + s * 1.2, 3.8), (front + s * 2.0, 5.0), (front + s * 2.0, h)], 0.13)
        f.band([(front + s * 2.0, h - 0.28), (front + s * w, h - 0.28)], 0.45)
        f.disc(w / 2 + s * 0.2, 4.0, 1.62, 8)
    elif face == "south":
        f.groove([(w * 0.27, 0), (w * 0.27, h)], 0.13)
        f.groove([(w * 0.73, 0), (w * 0.73, h)], 0.13)
        f.band([(0, h - 0.28), (w, h - 0.28)], 0.45)
        for i in range(3):
            f.put((np.abs(f.x - w / 2) < 0.9) & (np.abs(f.y - 3.4 - i * 0.8) < 0.18), p["void"])
    elif face == "up":
        f.groove([(w * 0.25, 0), (w * 0.25, h)], 0.13)
        f.groove([(w * 0.75, 0), (w * 0.75, h)], 0.13)


def chest(f, face):
    w, h = f.w, f.h
    if face == "north":
        # Нагрудник: окантовка ворота, каналы от плеч к солнцу, нижний край клином
        f.band([(1.6, 0), (3.2, 1.05), (w - 3.2, 1.05), (w - 1.6, 0)], 0.5)
        f.band([(0, h - 1.0), (2.6, h - 0.3), (w - 2.6, h - 0.3), (w, h - 1.0)], 0.55)
        for s in (-1, 1):
            c = w / 2
            f.circuit([(c + s * 4.9, 0.4), (c + s * 4.9, 1.3), (c + s * 3.9, 2.1), (c + s * 2.7, 2.1)], 0.3, [(c + s * 4.0, 2.05)])
            f.circuit([(c + s * w / 2, 3.1), (c + s * 4.2, 3.1), (c + s * 3.3, 4.0), (c + s * 2.4, 4.0)], 0.24)
            f.groove([(c + s * 5.0, 3.7), (c + s * 3.6, h - 1.0)], 0.12)
        f.blend(0.35 * np.exp(-np.clip(np.hypot(f.x - w / 2, f.y - 3.0) - 2.2, 0, None) / 0.35), f.pal["marble_lo"])
    elif face == "south":
        f.band([(0, 0.3), (w, 0.3)], 0.5)
        f.band([(0, h - 0.3), (w, h - 0.3)], 0.5)
        f.groove([(1.6, 0.7), (1.6, h - 0.7)])
        f.groove([(w - 1.6, 0.7), (w - 1.6, h - 0.7)])
    elif face in ("east", "west"):
        f.band([(0, h - 0.3), (w, h - 0.3)], 0.55)
        f.circuit([(0, 3.1), (w * 0.35, 3.1), (w * 0.6, 4.2), (w, 4.2)], 0.24)
        f.groove([(w / 2, 0), (w / 2, 2.6)], 0.12)
    elif face == "up":
        f.frame(0.45)


def pauldron(f, face):
    """Наплечник: широкая окантовка, полусолнце с лучами на внешней стороне, канал дугой."""
    w, h, p = f.w, f.h, f.pal
    if face == "up":
        f.frame(0.5)
        half_sun(f, w / 2, h / 2, 1.35, full=True)
        return
    if face == "down":
        return
    f.band([(0, h - 0.33), (w, h - 0.33)], 0.62)
    f.band([(0, 0.26), (w, 0.26)], 0.46)
    if face in ("east", "west"):
        half_sun(f, w / 2, h - 0.85, 1.25)
        f.circuit([(0.7, h - 0.75), (0.7, 1.4), (1.35, 0.85), (w - 1.35, 0.85), (w - 0.7, 1.4), (w - 0.7, h - 0.75)], 0.22)
    else:
        f.circuit([(0, 1.35), (w * 0.35, 1.35), (w * 0.6, 2.4), (w, 2.4)], 0.26, [(w * 0.35, 1.35)])


def half_sun(f, cx, cy, r, full=False):
    p = f.pal
    rays = 12
    for i in range(rays):
        a = math.tau * i / rays + (0 if full else math.pi / rays)
        if not full and math.sin(a) > -0.05:
            continue
        reach = r * (1.75 if i % 2 == 0 else 1.4)
        for k, col in ((0.30, p["line"]), (0.19, p["gold"])):
            f.put(f.poly([(cx + math.cos(a + k) * r * 0.95, cy + math.sin(a + k) * r * 0.95), (cx + math.cos(a) * (reach + (0.16 if k > 0.2 else 0)), cy + math.sin(a) * (reach + (0.16 if k > 0.2 else 0))),
                          (cx + math.cos(a - k) * r * 0.95, cy + math.sin(a - k) * r * 0.95)]), col)
    dx, dy = f.x - cx, f.y - cy
    d = np.hypot(dx, dy)
    top = np.ones_like(d, bool) if full else dy < 0
    f.put((d < r) & top, p["line"])
    f.put((d < r - 0.14) & top, f.gold_ramp(0.5 + 0.42 * (dx * 0.5 + dy * 0.86) / r))


def sun(f, face):
    """Золотое солнце: лучи вырезаны по контуру, в середине — выпуклый диск."""
    if face != "north":
        f.alpha[:] = False
        return
    p, c, r = f.pal, f.w / 2, 1.28
    keep = np.zeros_like(f.alpha)
    d = np.hypot(f.x - c, f.y - c)
    fill = np.zeros_like(keep)
    for i in range(16):
        a = math.tau * i / 16
        reach = 2.48 if i % 4 == 0 else 2.15 if i % 2 == 0 else 1.8
        keep |= f.poly([(c + math.cos(a + 0.24) * r * 0.9, c + math.sin(a + 0.24) * r * 0.9), (c + math.cos(a) * reach, c + math.sin(a) * reach),
                        (c + math.cos(a - 0.24) * r * 0.9, c + math.sin(a - 0.24) * r * 0.9)])
        fill |= f.poly([(c + math.cos(a + 0.15) * r * 0.9, c + math.sin(a + 0.15) * r * 0.9), (c + math.cos(a) * (reach - 0.22), c + math.sin(a) * (reach - 0.22)),
                        (c + math.cos(a - 0.15) * r * 0.9, c + math.sin(a - 0.15) * r * 0.9)])
    f.col[:] = p["gold_lo"]
    f.put(fill, f.gold_ramp(0.2 + 0.5 * f.y / f.h))
    f.put(d < r + 0.1, p["line"])
    light = 0.5 + 0.5 * ((f.x - c) * 0.5 + (f.y - c) * 0.86) / r
    f.put(d < r - 0.04, f.gold_ramp(light))
    f.blend(np.where((d > r * 0.66) & (d < r * 0.76), 0.6, 0), p["gold_lo"])
    f.put(np.hypot(f.x - c + 0.42, f.y - c + 0.5) < 0.2, p["gold_hi"])
    f.alpha = keep | (d < r + 0.1)


def back(f):
    """Спинной радиатор: золотая рама, тёмные щели с голубым жаром, вертикальный канал."""
    w, h, p = f.w, f.h, f.pal
    f.col[:] = p["metal"]
    f.blend(0.4 + 0.3 * f.noise(1.2), p["metal_lo"])
    for i in range(5):
        y = 1.25 + i * 1.12
        for s in (-1, 1):
            cx = w / 2 + s * 1.55
            f.put((np.abs(f.x - cx) < 1.05) & (np.abs(f.y - y) < 0.36), p["void"])
            f.put((np.abs(f.x - cx) < 0.9) & (np.abs(f.y - y - 0.08) < 0.12), p["cyan"], True)
            f.blend(np.where((np.abs(f.x - cx) < 1.05) & (np.abs(f.y - y + 0.44) < 0.08), 0.9, 0), p["metal_hi"])
    f.rod(w / 2, 0.55)
    f.frame(0.5)


def blade(f, face):
    """Кристаллический клинок: дол, скошенные плоскости, светящаяся кромка."""
    w, h, p = f.w, f.h, f.pal
    if min(w, h) <= 1:
        # Лезвие и остриё
        f.col[:] = p["cyan_hi"]
        f.lit[:] = True
        f.put(f.edge() < 0.16, p["cyan"], True)
        return
    t, along = (f.y / h, f.x) if w > h else (f.x / w, f.y)
    f.col[:] = p["blade"]
    f.put(t < 0.5, p["blade_hi"])
    f.blend(0.5 * np.clip(np.abs(t - 0.5) * 2, 0, 1), p["blade_lo"])
    # Косые грани кристалла
    facet = np.floor((along + (t - 0.5) * 1.6) / 2.3).astype(int) % 2 == 0
    f.blend(np.where(facet, 0.16, 0), p["cyan"])
    f.put(np.abs(t - 0.5) < 0.12, p["cyan_lo"])
    f.put(np.abs(t - 0.5) < 0.055, p["cyan"], True)
    f.put((t < 0.12) | (t > 0.88), p["cyan"], True)
    f.put((t < 0.05) | (t > 0.95), p["cyan_hi"], True)


# ===== Пиксельные рисунки главных деталей =====
# Голосование хорошо передаёт фактуру, но лицо, солнце и окантовку надёжнее поставить попиксельно.
# M m l h — мрамор (основной, тень, глубокая тень, блик); G g Y — золото (основное, тень, блик);
# k K n — механика; C W — свечение (основное, яркое), c — тусклый канал; v — провал; . — вырез; пробел — как есть.
INK = {"M": "marble", "m": "cloud", "l": "marble_lo", "h": "marble_hi", "G": "gold", "g": "gold_lo", "Y": "gold_hi", "k": "metal", "K": "metal_lo",
       "n": "metal_hi", "C": "cyan", "W": "cyan_hi", "c": "cyan_lo", "v": "void", "b": "blade", "B": "blade_hi", "d": "blade_lo"}
DISC = ("YGG", "Gvg", "Ggg")
PIXELS = {
    ("helmet", "north"): ("hhMMhm", "hMMMMm", "GGMMGG", "vvGGvv", "WCCCCW", "vvCCvv", "MmvvmM"),
    ("helmet", "east"): ("hhhMMm", "MMMMMm", "GMMMMm", "vMMMMm", "CCMMMm", "vMmMMl", "MGGGGG"),
    ("helmet", "west"): ("mMMhhh", "mMMMMM", "mMMMMG", "mMMMMv", "mMMMCC", "lMMmMv", "GGGGGM"),
    ("helmet", "south"): ("hhMMhh", "hmMMmM", "MmMMmM", "MmvvmM", "MmMMml", "MmvvmM", "GGGGGG"),
    ("helmet", "up"): ("hMMMMh", "MmMMmM", "MmMMmM", "MmMMmM", "MmMMmM", "MMmmMM"),
    ("sun", "north"): ("G.Y.G", ".YYG.", "YYCGG", ".GGg.", "G.G.g"),
    ("chest", "north"): ("GGGGGGGGGGG", "hCMMMhMMMCm", "MCCMMMMMCCm", "MMCMMMMMCMm", "MmMMMMMMMml", "GGGGGGGGGGG"),
    ("chest", "south"): ("GGGGGGGGGGG", "hMmMMMMMmMm", "MMmMMMMMmMm", "MMmMMMMMmMm", "MMmMMMMMmml", "GGGGGGGGGGG"),
    ("chest", "east"): ("GGGGGG", "hMMhMm", "MMMMMm", "CCMMMm", "MCCCCC", "GGGGGG"),
    ("chest", "west"): ("GGGGGG", "hMMhMm", "MMMMMm", "MMMMCC", "CCCCCm", "GGGGGG"),
    ("belly", "north"): ("hMCMMMCMm", "MMCmMmCMm", "mMMmMmMml"),
    ("back", "south"): ("GYYYYYG", "GKKGKKg", "GCCGCCg", "GKKGKKg", "GCCGCCg", "GKKGKKg", "ggggggg"),
    ("pelvis", "north"): ("GGGGGGGG", "hMMMMMMm", "MMGGGGMl"),
    ("tasset", "north"): ("GMG", "GMG", "GMG", "GmG", ".G."),
    ("pauldron", "north"): ("YGGGGG", "hMMMMm", "MCCCMm", "GGGGGg"),
    ("pauldron", "south"): ("YGGGGG", "hMMMMm", "MMMMMl", "GGGGGg"),
    ("pauldron", "east"): ("YGGGGGG", "hMMGMMm", "CMGYGMC", "GGGGGGg"),
    ("pauldron", "west"): ("YGGGGGG", "hMMGMMm", "CMGYGMC", "GGGGGGg"),
    ("pauldron", "up"): ("GGGGGG", "GMMMMG", "GMMMMG", "GMGGMG", "GMMMMG", "GMMMMG", "GGGGGG"),
    ("lame", "north"): ("hm", "Mm", "GG"), ("lame", "south"): ("hm", "Mm", "GG"),
    ("lame", "east"): ("hMMMMm", "MMMMMl", "GGGGGG"), ("lame", "west"): ("hMMMMm", "MMMMMl", "GGGGGG"),
    ("bracer", "north"): ("GGGGG", "hMCMm", "MMCCm", "GGGGG"), ("bracer", "south"): ("GGGGG", "hMMMm", "MMMMl", "GGGGG"),
    ("bracer", "east"): ("GGGGG", "hMCMm", "MCCMm", "GGGGG"), ("bracer", "west"): ("GGGGG", "hMCMm", "MMCCm", "GGGGG"),
    ("upperarm", "east"): ("hCm", "MCm", "MCm", "Mml"), ("upperarm", "west"): ("hCm", "MCm", "MCm", "Mml"),
    ("upperarm", "north"): ("hMm", "MMm", "MMm", "Mml"), ("upperarm", "south"): ("hMm", "MMm", "MMm", "Mml"),
    ("elbow", "east"): ("GYGg", "gvgg"), ("elbow", "west"): ("GYGg", "gvgg"), ("elbow", "north"): ("YGGg", "gggg"), ("elbow", "south"): ("YGGg", "gggg"),
    ("thigh", "north"): ("hMm", "MMm", "MMm", "MMm", "MMm", "Mml"),
    ("thigh", "east"): ("hMCm", "MMCm", "MCCm", "MCMm", "MCMm", "MMml"), ("thigh", "west"): ("hCMm", "MCMm", "MCCm", "MMCm", "MMCm", "MMml"),
    ("thigh", "south"): ("hMm", "MMm", "mmm", "MMm", "MMm", "Mml"),
    ("greave", "north"): ("YGGGG", "hGGGm", "MMGMm", "MCMCm", "MCMCm", "GGGGG"),
    ("greave", "south"): ("GGGGG", "hKgKm", "MKgKm", "MKgKm", "MKgKm", "GGGGG"),
    ("greave", "east"): ("GGGGG", "hMCMm", "MMCMm", "MCCMm", "MCMml", "GGGGG"), ("greave", "west"): ("GGGGG", "hMCMm", "MMCMm", "MMCCm", "MMmCl", "GGGGG"),
    ("guard", "north"): ("YG", "Gg", "gg", "Gg", "Gg"), ("guard", "south"): ("YG", "Gg", "gg", "Gg", "Gg"),
}


def pixels(f, face, mat):
    """Попиксельный рисунок грани: цвет, непрозрачность, свечение — или None, если рисунка под этот размер нет."""
    name = next((p[1:] for p in mat.split("+") if p.startswith("@")), "")
    rows = PIXELS.get((name, face))
    if name == "disc" and f.w == 3 and f.h == 3:
        rows = DISC
    if mat.split("+")[0] == "blade" and min(f.w, f.h) == 2:
        # Клинок: светлая грань и светящаяся кромка, редкие сколы кристалла
        long = "".join("b" if i % 5 == 3 else "B" for i in range(max(f.w, f.h)))
        rows = (long, "C" * f.w) if f.h == 2 else tuple(c + "C" for c in long)
    if SCALE != 1 or rows is None or len(rows) != f.h or any(len(r) != f.w for r in rows):
        return None
    rgb, solid, lit = f.result(SHADE[face])
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch == " ":
                continue
            solid[y, x] = ch != "."
            lit[y, x] = ch in "CW"
            if ch != ".":
                k = 1.0 if lit[y, x] else SHADE[face] * (1 + f.rnd.uniform(-0.035, 0.035))
                ink = np.array(f.pal[INK[ch]], float)
                if ch == "g":  # тень золота мягче, чем тёмный шов
                    ink = ink * 0.45 + np.array(f.pal["gold"], float) * 0.55
                rgb[y, x] = np.clip(ink * k, 0, 255)
    return rgb, solid, lit


def paint_hd(bones, tw, th, variant, seed, faces):
    """@return цвет и свечение размером (tw × th) · SCALE."""
    size = (th * SCALE, tw * SCALE)
    px, glow = np.zeros(size + (4,), np.uint8), np.zeros(size + (4,), np.uint8)
    n = 0
    for b in bones:
        for c in b.cubes:
            n += 1
            for i, (face, (fx, fy, fw, fh)) in enumerate(faces(c).items()):
                f = Face(fw, fh, PAL[variant], random.Random(seed * 1000 + n * 10 + i))
                design(f, face, c.mat)
                rgb, solid, lit = pixels(f, face, c.mat) or f.result(SHADE[face])
                y, x = fy * SCALE, fx * SCALE
                block = np.dstack([rgb, np.where(solid, 255, 0).astype(np.uint8)])
                block[~solid] = 0
                px[y:y + fh * SCALE, x:x + fw * SCALE] = block
                g = block.copy()
                g[~(lit & solid)] = 0
                glow[y:y + fh * SCALE, x:x + fw * SCALE] = g
    return px, glow
