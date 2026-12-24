"""
Просмотр моделей GeckoLib без запуска игры: geo + текстура + поза из анимации → PNG.

    python tools/geo_view/view.py out.png geo.json tex.png [anim.json:имя:время] [yaw,pitch]

Как модуль: render(geo, tex, pose=..., yaw=.., pitch=.., scale=..) → PIL.Image; pose(anim, имя, t) → поза.
Оси файла: x — вправо при взгляде спереди, −z — вперёд. Знаки поворотов как в GeckoLib.
"""
import json
import math
import sys

import numpy as np
from PIL import Image

LIGHT = {"up": 1.0, "down": 0.55, "north": 0.88, "south": 0.8, "xmin": 0.72, "xmax": 0.68}


def rot(rx, ry, rz):
    a, b, c = (math.radians(v) for v in (-rx, ry, -rz))
    X = np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])
    Y = np.array([[math.cos(b), 0, math.sin(b)], [0, 1, 0], [-math.sin(b), 0, math.cos(b)]])
    Z = np.array([[math.cos(c), -math.sin(c), 0], [math.sin(c), math.cos(c), 0], [0, 0, 1]])
    return Z @ Y @ X


def _num(v, t):
    if isinstance(v, (int, float)):
        return float(v)
    try:
        return float(v)
    except ValueError:  # простые формулы молока: только query.anim_time и math.sin/cos
        env = {"math": type("m", (), {"sin": staticmethod(lambda d: math.sin(math.radians(d))),
                                      "cos": staticmethod(lambda d: math.cos(math.radians(d)))}),
               "query": type("q", (), {"anim_time": t})}
        return float(eval(v.lower(), {"__builtins__": {}}, env))


def _vec(v, t):
    if isinstance(v, dict):
        v = v.get("vector", v.get("post", v.get("pre")))
        if isinstance(v, dict):
            v = v["vector"]
    if not isinstance(v, list):
        v = [v] * 3
    return np.array([_num(x, t) for x in v])


def channel(ch, t, default):
    if ch is None:
        return np.array(default, float)
    if isinstance(ch, dict) and "vector" not in ch and "post" not in ch:
        keys = sorted(ch, key=float)
        times = [float(k) for k in keys]
        if t <= times[0]:
            return _vec(ch[keys[0]], t)
        for i in range(1, len(keys)):
            if t <= times[i]:
                k = (t - times[i - 1]) / (times[i] - times[i - 1])
                return _vec(ch[keys[i - 1]], t) * (1 - k) + _vec(ch[keys[i]], t) * k
        return _vec(ch[keys[-1]], t)
    return _vec(ch, t)


def pose(path, name, t):
    a = json.load(open(path, encoding="utf-8"))["animations"][name]
    return {b: (channel(c.get("rotation"), t, (0, 0, 0)), channel(c.get("position"), t, (0, 0, 0)), channel(c.get("scale"), t, (1, 1, 1)))
            for b, c in a["bones"].items()}


def quads(geo, pose):
    """Грани: угол, рёбра по u и v (мировые), область текстуры, имя грани."""
    g = json.load(open(geo, encoding="utf-8"))["minecraft:geometry"][0] if isinstance(geo, str) else geo
    bones = {b["name"]: b for b in g["bones"]}
    done = {}

    def matrix(name):
        if name in done:
            return done[name]
        b = bones[name]
        R, T = matrix(b["parent"]) if b.get("parent") in bones else (np.eye(3), np.zeros(3))
        p = np.array(b.get("pivot", [0, 0, 0]), float)
        pr, pp, ps = (pose or {}).get(name, (np.zeros(3), np.zeros(3), np.ones(3)))
        base = np.array(b.get("rotation", [0, 0, 0]), float)
        M = rot(*(base + pr)) @ np.diag(ps)
        done[name] = R @ M, R @ (p + pp - M @ p) + T
        return done[name]

    out = []
    for name, b in bones.items():
        R, T = matrix(name)
        for c in b.get("cubes", []):
            o, s = np.array(c["origin"], float), np.array(c["size"], float)
            inf = c.get("inflate", 0)
            lo, hi = o - inf, o + s + inf
            CR, CT = np.eye(3), np.zeros(3)
            if c.get("rotation"):
                p = np.array(c.get("pivot", [0, 0, 0]), float)
                CR = rot(*c["rotation"])
                CT = p - CR @ p
            w, h, d = (math.ceil(v) if isinstance(c["uv"], list) else v for v in s)
            if isinstance(c["uv"], list):
                u, v = c["uv"]
                uv = {"xmin": (u, v + d, d, h), "north": (u + d, v + d, w, h), "xmax": (u + d + w, v + d, d, h),
                      "south": (u + 2 * d + w, v + d, w, h), "up": (u + d, v, w, d), "down": (u + d + w, v, w, d)}
                if c.get("mirror", b.get("mirror")):
                    uv = {k: (a + c1, b1, -c1, d1) for k, (a, b1, c1, d1) in uv.items()}
                    uv["xmin"], uv["xmax"] = uv["xmax"], uv["xmin"]
            else:
                uv = {}
                for k, f in c["uv"].items():
                    uv[{"east": "xmin", "west": "xmax"}.get(k, k)] = (*f["uv"], *f["uv_size"])
            x0, y0, z0 = lo
            x1, y1, z1 = hi
            F = {"north": ((x0, y1, z0), (x1, y1, z0), (x0, y0, z0)), "south": ((x1, y1, z1), (x0, y1, z1), (x1, y0, z1)),
                 "xmin": ((x0, y1, z1), (x0, y1, z0), (x0, y0, z1)), "xmax": ((x1, y1, z0), (x1, y1, z1), (x1, y0, z0)),
                 "up": ((x0, y1, z1), (x1, y1, z1), (x0, y1, z0)), "down": ((x0, y0, z1), (x1, y0, z1), (x0, y0, z0))}
            for k, r in uv.items():
                P = [R @ (CR @ np.array(q) + CT) + T for q in F[k]]
                out.append((P[0], P[1] - P[0], P[2] - P[0], r, k))
    return g, out


def render(geo, tex, pose=None, yaw=-32, pitch=18, scale=8, size=None, bg=(104, 110, 122, 255), glow=None, center=None):
    g, Q = quads(geo, pose)
    im = np.array((Image.open(tex) if isinstance(tex, str) else tex).convert("RGBA"))
    gm = None if glow is None else np.array(Image.open(glow).convert("RGBA"))
    kx, ky = im.shape[1] / g["description"]["texture_width"], im.shape[0] / g["description"]["texture_height"]
    a, b = math.radians(yaw), math.radians(pitch)
    Y = np.array([[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])
    X = np.array([[1, 0, 0], [0, math.cos(b), math.sin(b)], [0, -math.sin(b), math.cos(b)]])
    V = X @ Y
    pts = np.array([V @ p for q in Q for p in (q[0], q[0] + q[1], q[0] + q[2], q[0] + q[1] + q[2])])
    if size is None:
        lo, hi = pts.min(0), pts.max(0)
        size = (int((hi[0] - lo[0]) * scale) + 16, int((hi[1] - lo[1]) * scale) + 16)
        ox, oy = -lo[0] * scale + 8, hi[1] * scale + 8
    else:
        cx, cy = center or (0, 16)
        ox, oy = size[0] / 2 - cx * scale, size[1] / 2 + cy * scale
    W, H = size
    img = np.zeros((H, W, 4), float)
    img[:] = bg
    zb = np.full((H, W), 1e9)
    for p, eu, ev, (tu, tv, tw, th), face in Q:
        p, eu, ev = V @ p, V @ eu, V @ ev
        n = np.cross(eu, ev)
        det = (eu[0] * -ev[1] + ev[0] * eu[1]) * scale * scale
        if abs(det) < 1e-6:
            continue
        P0 = np.array([p[0] * scale + ox, oy - p[1] * scale])
        U, W2 = np.array([eu[0], -eu[1]]) * scale, np.array([ev[0], -ev[1]]) * scale
        c = np.array([P0, P0 + U, P0 + W2, P0 + U + W2])
        x0, y0 = np.maximum(np.floor(c.min(0)).astype(int), 0)
        x1, y1 = np.minimum(np.ceil(c.max(0)).astype(int) + 1, [W, H])
        if x0 >= x1 or y0 >= y1:
            continue
        ys, xs = np.mgrid[y0:y1, x0:x1]
        dx, dy = xs + 0.5 - P0[0], ys + 0.5 - P0[1]
        D = U[0] * W2[1] - W2[0] * U[1]
        s, t = (dx * W2[1] - W2[0] * dy) / D, (U[0] * dy - dx * U[1]) / D
        z = p[2] + s * eu[2] + t * ev[2]
        ok = (s >= 0) & (s < 1) & (t >= 0) & (t < 1) & (z < zb[y0:y1, x0:x1])
        if not ok.any():
            continue
        px = np.clip(((tu + s[ok] * tw) * kx).astype(int), 0, im.shape[1] - 1)
        py = np.clip(((tv + t[ok] * th) * ky).astype(int), 0, im.shape[0] - 1)
        col = im[py, px].astype(float)
        vis = col[:, 3] > 25
        light = LIGHT[face]
        rgb = col[:, :3] * light
        if gm is not None:
            gc = gm[np.clip(py * gm.shape[0] // im.shape[0], 0, gm.shape[0] - 1), np.clip(px * gm.shape[1] // im.shape[1], 0, gm.shape[1] - 1)]
            rgb = np.where(gc[:, 3:] > 25, gc[:, :3] * 1.0, rgb)
        yy, xx = ys[ok][vis], xs[ok][vis]
        al = col[vis, 3:] / 255
        img[yy, xx, :3] = rgb[vis] * al + img[yy, xx, :3] * (1 - al)
        img[yy, xx, 3] = 255
        zb[yy, xx] = z[ok][vis]
    return Image.fromarray(np.clip(img, 0, 255).astype("uint8"), "RGBA")


def row(images, bg=(104, 110, 122, 255), gap=6):
    h = max(i.height for i in images)
    out = Image.new("RGBA", (sum(i.width + gap for i in images), h), bg)
    x = 0
    for i in images:
        out.paste(i, (x, h - i.height))
        x += i.width + gap
    return out


if __name__ == "__main__":
    out, geo, tex, *rest = sys.argv[1:]
    p = None
    if rest and rest[0] and ":" in rest[0]:
        path, name, t = rest[0].rsplit(":", 2)
        p = pose(path, name, float(t))
    yaw, pitch = map(float, rest[1].split(",")) if len(rest) > 1 else (-32, 18)
    render(geo, tex, p, yaw, pitch).save(out)
