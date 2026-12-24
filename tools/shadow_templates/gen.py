"""
Шаблонные теневые воины: целитель, танк, ремесленник (модель, текстура, анимации — по docs/refs/warrior_*.jpg)
и анимации для готовых моделей автора — мечника и мага (их модели и текстуры не меняются).

    python tools/shadow_templates/gen.py [превью.png] [имя,имя…]

Время ударов совпадает с замахом в коде: мечник 7, целитель 8, танк 9, маг 6 тиков.
"""
import json
import math
import os
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path[:0] = [HERE, os.path.join(HERE, "..", "castellan_mobs"), os.path.join(HERE, "..", "geo_view")]
import paint  # noqa: E402  свой paint.py — раньше чужих
sys.path.append(os.path.join(HERE, "..", "rift_mobs"))
from gen_base import Bone, C, anim, check_uv, faces, geo_json, mirror, pack  # noqa: E402
import view  # noqa: E402

ROOT = "src/main/resources/assets/moon_dark/"
TEX = ROOT + "textures/entity/dark_warrior/"


def R(origin, size, mat, rot, pivot=None):
    return C(origin, size, mat, rotation=list(rot), pivot=list(pivot or (origin[0] + size[0] / 2, origin[1], origin[2] + size[2] / 2)))


def both(cubes):
    return cubes + mirror(cubes)


def loop(t, **bones):
    return anim(t, True, {b: v if isinstance(v, dict) else {"rotation": {0.0: v[0], t / 2: v[1], t: v[0]}} for b, v in bones.items()})


def keys(length, **bones):
    out = {}
    for b, v in bones.items():
        if isinstance(v, dict):
            out[b] = v
            continue
        k = {0.0: [0, 0, 0]}
        k.update({float(t): r for t, r in v})
        k.setdefault(float(length), [0, 0, 0])
        out[b] = {"rotation": k}
    return anim(length, False, out)


def walk(t, leg, arm, bob=0.5, lean=3, extra=None, arm_r=None):
    h, q = t / 2, t / 4
    b = {
        "legR": ([leg, 0, 0], [-leg, 0, 0]), "legL": ([-leg, 0, 0], [leg, 0, 0]),
        "shinR": {"rotation": {0.0: [6, 0, 0], q: [0, 0, 0], h: [0, 0, 0], h + q: [leg * 1.3, 0, 0], t: [6, 0, 0]}},
        "shinL": {"rotation": {0.0: [0, 0, 0], q: [leg * 1.3, 0, 0], h: [6, 0, 0], h + q: [0, 0, 0], t: [0, 0, 0]}},
        "armR": arm_r or ([-arm, 0, 2], [arm, 0, 2]), "armL": ([arm, 0, -2], [-arm, 0, -2]),
        "torso": {"rotation": {0.0: [lean, 4, 0], h: [lean, -4, 0], t: [lean, 4, 0]}},
        "root": {"position": {0.0: [0, 0, 0], q: [0, bob, 0], h: [0, 0, 0], h + q: [0, bob, 0], t: [0, 0, 0]}},
        "head": ([-lean, -4, 0], [-lean, 4, 0]),
    }
    b.update(extra or {})
    return loop(t, **b)


def fall(length=1.0, **extra):
    """Смерть: колени подгибаются, тело валится вперёд."""
    b = {
        "root": {"position": {0.0: [0, 0, 0], 0.4: [0, -5, 0], length: [0, -10, 2]}, "rotation": {0.0: [0, 0, 0], 0.4: [4, 0, 0], length: [84, 0, 6]}},
        "legR": [(0.4, [-46, 0, 0]), (length, [4, 0, 4])], "legL": [(0.4, [-40, 0, 0]), (length, [10, 0, -5])],
        "shinR": [(0.4, [96, 0, 0]), (length, [8, 0, 0])], "shinL": [(0.4, [90, 0, 0]), (length, [14, 0, 0])],
        "torso": [(0.4, [18, 0, 0]), (length, [4, 0, 0])], "head": [(0.4, [26, 0, 0]), (length, [-16, 30, 0])],
        "armR": [(0.4, [-14, 0, 10]), (length, [-150, 0, 24])], "armL": [(0.4, [-14, 0, -10]), (length, [-20, 0, -30])],
    }
    b.update(extra)
    return keys(length, **b)


def legs(x, w, mat, boot, hip=12, knee=6.4, foot=1.6):
    """Нога: бедро, голень в сапоге, носок. x — внутренний край."""
    thigh = [C([-x - w, knee - 0.4, -w / 2], [w, hip - knee + 0.6, w], mat)]
    shin = [C([-x - w - 0.2, 0, -w / 2 - 0.2], [w + 0.4, knee, w + 0.4], boot), C([-x - w - 0.2, 0, -w / 2 - 0.2 - foot], [w + 0.4, 2.6, foot], boot)]
    cx = -x - w / 2
    return [Bone("legR", "root", [cx, hip, 0], thigh), Bone("shinR", "legR", [cx, knee, 0], shin),
            Bone("legL", "root", [-cx, hip, 0], mirror(thigh)), Bone("shinL", "legL", [-cx, knee, 0], mirror(shin))]


def tails(z, top, n=4, h=8, w=2.0, spread=2.5, mat="tatter@rune"):
    out = []
    for i in range(n):
        k = i - (n - 1) / 2
        out.append(R([k * spread - w / 2, top - h - abs(k) * 0.6, z], [w, h, 0.5], mat, [-4, 0, k * -5], [k * spread, top, z]))
    return out


# ===================== Целитель =====================

def healer():
    sleeve = [C([-8, 17.4, -2.2], [4, 6.4, 4.4], "char@hem")]
    fore = [C([-7.7, 13.4, -1.9], [3.4, 4.6, 3.8], "wrap"), C([-7.8, 11.2, -2], [3.6, 2.4, 4], "glove@rune")]
    staff = [C([5.2, 4 + i * 4, -3.6 + (0.35 if i % 2 else -0.35)], [1.2, 4.2, 1.2], "bark") for i in range(7)] + [
        C([4.6, 31.4, -4.2], [2.4, 1.6, 2.4], "bark"), R([5, 32.6, -3.8], [1.6, 6, 1.6], "crystal", [0, 45, 0]),
        R([4.3, 32.4, -3.6], [1.3, 4, 1.3], "crystal", [0, 0, -26]), R([6, 32.4, -3.6], [1.3, 4, 1.3], "crystal", [0, 0, 26]), R([5.2, 32.4, -4.4], [1.3, 3.4, 1.3], "crystal", [28, 0, 0])]
    orb = [C([-7.6, 13.6, -8], [3.2, 3.2, 3.2], "orb"), R([-7.6, 13.6, -8], [3.2, 3.2, 3.2], "orb", [0, 45, 45], [-6, 15.2, -6.4])]
    ring = [R([-6.4, 15, -6.4 - 3.6], [0.8, 1.2, 0.8], "crystal", [0, i * 72, 20], [-6, 15.2, -6.4]) for i in range(5)]
    bones = [
        Bone("root", None, [0, 12, 0], []),
        Bone("torso", "root", [0, 12, 0], [
            C([-4, 12, -2.2], [8, 12, 4.4], "char@front"), C([-4.4, 12.4, -2.6], [8.8, 1.9, 5.2], "wrap"),
            C([-5.8, 19.2, -3.1], [11.6, 5, 6.2], "char@hem"), C([-3.4, 23.6, -2.8], [6.8, 1.2, 5.6], "char")]),
        Bone("cape", "torso", [0, 23, 2.9], [C([-4.9, 12.6, 3], [9.8, 10.4, 0.7], "char@cape")]),
        Bone("skirt", "torso", [0, 13, 0], [C([-1.8, 3.6, -2.8], [3.6, 9, 0.5], "tatter"), *both([C([-4.7, 6.6, -2.9], [2.7, 6.2, 5.8], "char@tasset")]), *tails(2.8, 13)]),
        Bone("lantern", "torso", [-5.2, 12.4, 0], [C([-5.6, 9.6, -0.4], [0.6, 3, 0.6], "silver"), C([-6.7, 5.8, -1.5], [2.8, 3.8, 2.8], "lantern"), C([-7, 9.4, -1.8], [3.4, 0.7, 3.4], "silver"), C([-7, 5.2, -1.8], [3.4, 0.7, 3.4], "silver")]),
        Bone("head", "torso", [0, 24, 0], [
            C([-3.6, 24, -3.4], [7.2, 7.6, 6.8], "char"), C([-3.1, 24.4, -4], [6.2, 6.8, 0.9], "mask"),
            C([-4.6, 23.8, -2.4], [9.2, 9, 7], "char"), *both([C([-4.7, 23.8, -5], [1.5, 8.2, 2.8], "char@rim")]), C([-4.7, 31, -5], [9.4, 1.9, 2.8], "char@rim"),
            R([-2.6, 31.6, -4.6], [5.2, 2.2, 7.6], "char", [-6, 0, 0]), C([-3, 27, 4.4], [6, 4.4, 1.2], "char")]),
        Bone("armR", "torso", [-6, 22.4, 0], sleeve), Bone("foreR", "armR", [-6, 17.6, 0], fore),
        Bone("orb", "foreR", [-6, 15.2, -6.4], orb), Bone("motes", "orb", [-6, 15.2, -6.4], ring),
        Bone("armL", "torso", [6, 22.4, 0], mirror(sleeve)), Bone("foreL", "armL", [6, 17.6, 0], mirror(fore)), Bone("staff", "foreL", [6, 12.4, -3], staff),
        *legs(0.1, 3.8, "char", "boot"),
    ]
    # В покое правая ладонь держит сферу перед собой, левая — посох
    ar, fr, al, fl = [-14, 0, 4], [-52, 0, 0], [-8, 0, -6], [-18, 0, 0]
    st = {"rotation": {0.0: [26, 0, 6]}}
    orbit = lambda t: {"rotation": {0.0: [0, 0, 0], t: [0, 360, 0]}}
    hold = dict(foreR=(fr, [-56, 0, 0]), foreL=(fl, fl), staff=st)
    anims = {
        "idle": loop(4.0, torso=([0, 0, 0], [1.5, 0, 0]), head=([0, 0, 0], [-2, 6, 0]), armR=(ar, [-18, 0, 5]), armL=(al, [-10, 0, -7]), motes=orbit(4.0),
                     orb={"position": {0.0: [0, 0, 0], 2.0: [0, 0.9, 0], 4.0: [0, 0, 0]}}, cape=([3, 0, 0], [6, 0, 0]), skirt=([0, 0, 0], [2, 0, 0]), lantern=([0, 0, 3], [0, 0, -3]), **hold),
        "walk": walk(1.0, 28, 10, extra=dict(armR=(ar, [-20, 0, 4]), armL=(al, [-14, 0, -6]), motes=orbit(1.0), cape=([14, 0, 0], [20, 0, 0]), skirt=([4, 0, 0], [9, 0, 0]), lantern=([10, 0, 6], [-10, 0, -4]), **hold)),
        # Луч посоха: 8-й тик
        "attack": keys(0.9, armL={"rotation": {0.0: al, 0.25: [-60, 0, -30], 0.4: [-96, 0, 8], 0.6: [-90, 0, 8], 0.9: al}}, foreL={"rotation": {0.0: fl, 0.25: [-60, 0, 0], 0.4: [-4, 0, 0], 0.6: [-8, 0, 0], 0.9: fl}},
                       staff={"rotation": {0.0: [26, 0, 6], 0.25: [100, 0, 0], 0.4: [74, 0, 0], 0.6: [74, 0, 0], 0.9: [26, 0, 6]}}, torso=[(0.25, [-6, -16, 0]), (0.4, [8, 14, 0])], cape=[(0.4, [18, 0, 0])]),
        # Лечение: сфера поднимается над головой и вспыхивает
        "heal": keys(1.0, armR={"rotation": {0.0: ar, 0.35: [-150, 0, 14], 0.7: [-150, 0, 14], 1.0: ar}}, foreR={"rotation": {0.0: fr, 0.35: [-14, 0, 0], 0.7: [-14, 0, 0], 1.0: fr}},
                     orb={"scale": {0.0: [1, 1, 1], 0.35: [1.2, 1.2, 1.2], 0.45: [2, 2, 2], 0.8: [0.8, 0.8, 0.8], 1.0: [1, 1, 1]}}, torso=[(0.35, [-8, 0, 0]), (0.7, [-8, 0, 0])], head=[(0.35, [-14, 0, 0]), (0.7, [-14, 0, 0])], cape=[(0.4, [16, 0, 0])]),
        "hurt": keys(0.3, torso=[(0.08, [-12, 6, 0])], head=[(0.08, [-14, 0, 0])]),
        "death": fall(orb={"scale": {0.0: [1, 1, 1], 0.4: [0.6, 0.6, 0.6], 1.0: [0.01, 0.01, 0.01]}}),
    }
    return "shadow_healer", bones, anims, (3, 3.4), 128


# ===================== Танк =====================

def tank():
    upper = [C([-12.6, 17, -3], [5.4, 8, 6], "steel@crack"), C([-13.8, 20.2, -4.4], [7, 5.2, 8.8], "steel@low"), C([-13, 25.2, -3.6], [5.6, 1.6, 7.2], "steel"), C([-8, 20.6, -3.8], [1.2, 6.4, 7.6], "silver")]
    fore = [C([-12.4, 11.6, -2.9], [5.2, 5.8, 5.8], "steel@edge"), C([-12, 9, -2.5], [4.4, 2.8, 5], "glove")]
    mace = [C([-10.6, 9.6, -10], [1.4, 1.4, 14], "bark"), C([-10.9, 9.3, 3.6], [2, 2, 1.6], "silver"), C([-12.1, 8.1, -16.4], [4.4, 4.4, 6.6], "steel@edge"),
            *[R([-10.7, 11.9, -14.4 + k], [1.6, 1.6, 1.6], "silver", [0, 0, a], [-9.9, 10.3, -13.6 + k]) for a in (0, 90, 180, 270) for k in (0,)], C([-10.8, 9.4, -17.4], [1.8, 1.8, 1.2], "silver")]
    shield = [C([4, 2.4, -6.6], [13, 24, 1.4], "steel@shield"), C([9.4, 12, -5.4], [2.4, 3, 2.6], "silver")]
    bones = [
        Bone("root", None, [0, 13, 0], []),
        Bone("torso", "root", [0, 13, 0], [
            C([-7, 15.6, -4], [14, 11, 8], "steel@chest"), C([-6, 12.6, -3.4], [12, 3.4, 6.8], "wrap"), C([-4.6, 26.2, -4.4], [9.2, 1.8, 8.4], "silver"), C([-4, 25.6, 3.4], [8, 3.4, 1.4], "steel")]),
        Bone("skirt", "torso", [0, 13.6, 0], [C([-2.4, 4, -4], [4.8, 9.6, 0.6], "tatter"), *both([C([-7, 6.8, -4.2], [4.2, 7, 8.4], "char@tasset")]), *tails(3.6, 13.6, 4, 9, 2.4, 3.2)]),
        Bone("head", "torso", [0, 27, 0], [C([-4.4, 27, -4.4], [8.8, 8.6, 8.8], "steel@helm"), C([-3.6, 35.6, -3.6], [7.2, 1.4, 7.2], "steel"), C([-2.2, 37, -2.2], [4.4, 0.6, 4.4], "steel")]),
        Bone("armR", "torso", [-9.4, 24, 0], upper), Bone("foreR", "armR", [-9.8, 17.2, 0], fore), Bone("mace", "foreR", [-9.9, 10.3, 0], mace),
        Bone("armL", "torso", [9.4, 24, 0], mirror(upper)), Bone("foreL", "armL", [9.8, 17.2, 0], mirror(fore)), Bone("shield", "foreL", [10.5, 13.4, -4], shield),
        *legs(0.6, 5, "char", "steel@edge", 13, 7, 2),
    ]
    al, fl = [-10, 0, -8], [-30, 0, 0]
    sh = {"rotation": {0.0: [40, -14, 6]}}
    ar, fr, mc = [4, 0, 6], [-14, 0, 0], {"rotation": {0.0: [22, 0, 0]}}
    hold = dict(foreL=(fl, fl), shield=sh, foreR=(fr, fr), mace=mc)
    anims = {
        "idle": loop(4.0, torso=([0, 0, 0], [2, 0, 0]), head=([0, 0, 0], [-1, 5, 0]), armR=(ar, [2, 0, 8]), armL=(al, [-12, 0, -9]), skirt=([0, 0, 0], [2, 0, 0]), **hold),
        "walk": walk(1.2, 26, 14, 0.7, 5, extra=dict(armR=([-10, 0, 6], [16, 0, 6]), armL=(al, [-16, 0, -8]), skirt=([4, 0, 0], [9, 0, 0]), **hold)),
        # Булава сверху: 9-й тик
        "attack": keys(1.0, armR={"rotation": {0.0: ar, 0.28: [-164, 0, 14], 0.45: [-44, 0, -10], 0.62: [-36, 0, -10], 1.0: ar}}, foreR={"rotation": {0.0: fr, 0.28: [-46, 0, 0], 0.45: [-6, 0, 0], 1.0: fr}},
                       mace={"rotation": {0.0: [22, 0, 0], 0.28: [-10, 0, 0], 0.45: [26, 0, 0], 1.0: [22, 0, 0]}}, torso=[(0.28, [-10, -18, 0]), (0.45, [20, 20, 0]), (0.62, [18, 18, 0])], root=[(0.45, [3, 0, 0])], head=[(0.45, [-14, -12, 0])]),
        # Толчок щитом: 9-й тик
        "bash": keys(0.9, armL={"rotation": {0.0: al, 0.25: [20, 0, -14], 0.45: [-76, 0, 6], 0.6: [-70, 0, 6], 0.9: al}}, foreL={"rotation": {0.0: fl, 0.25: [-70, 0, 0], 0.45: [-14, 0, 0], 0.9: fl}},
                     shield={"rotation": {0.0: [40, -14, 6], 0.25: [50, 0, 0], 0.45: [90, 0, 0], 0.6: [84, 0, 0], 0.9: [40, -14, 6]}}, torso=[(0.25, [-4, 20, 0]), (0.45, [14, -24, 0])], root=[(0.45, [4, 0, 0])]),
        "hurt": keys(0.3, torso=[(0.08, [-7, 4, 0])], head=[(0.08, [-10, 0, 0])]),
        "death": fall(1.1),
    }
    return "shadow_tank", bones, anims, (4, 3.4), 128


# ===================== Ремесленник =====================

def artisan():
    sleeve = [C([-8.2, 18, -2.3], [4.2, 6, 4.6], "indigo"), C([-8.4, 17, -2.5], [4.6, 1.4, 5], "indigo@top")]
    fore = [C([-7.8, 15.6, -1.9], [3.4, 2, 3.8], "skin"), C([-7.9, 13.4, -2], [3.6, 2.6, 4], "wrap"), C([-8, 10.8, -2.1], [3.8, 2.8, 4.2], "glove@lava")]
    hammer = [C([-6.7, 11.4, -9.6], [1.4, 1.4, 13], "wood"), C([-8.6, 9.6, -13.6], [5.2, 5, 4.2], "iron"), C([-9.2, 10, -13.2], [6.4, 4.2, 3.4], "steel"), C([-6.8, 14.4, -12.4], [1.6, 0.8, 1.8], "wood")]
    ore = [C([3.9, 11.6, -6.2], [4.4, 3.8, 4.4], "crystal"), R([4.2, 11.8, -6], [3.8, 3.8, 3.8], "crystal", [30, 40, 20], [6.1, 13.4, -4]), C([3.4, 12.6, -5], [5.4, 2, 2.4], "crystal")]
    tool = lambda x, h, m: [C([x, 13.6 - h, -3.5], [1, h, 0.8], m), C([x - 0.2, 12.8, -3.7], [1.4, 1.2, 1.1], "copper")]
    bones = [
        Bone("root", None, [0, 12, 0], []),
        Bone("torso", "root", [0, 12, 0], [
            C([-4.2, 12, -2.3], [8.4, 12, 4.6], "indigo"), C([-3.6, 14, -3], [7.2, 7.4, 0.8], "leather@apron"), *both([C([-3.4, 20.8, -2.8], [1.2, 3.6, 0.6], "leather"), C([-3.5, 20.6, -3.1], [1.4, 1, 0.5], "copper")]),
            C([-4.7, 12.6, -2.9], [9.4, 1.7, 5.8], "leather"), C([-1.4, 12.3, -3.5], [2.8, 2.2, 0.9], "copper"), *tool(-4.2, 4.6, "wood"), *tool(2.4, 3.6, "silver"), *tool(3.8, 5, "steel"),
            C([-4.8, 22.4, -2.9], [9.6, 2.2, 6], "indigo@hem"), C([-3.6, 21.4, 2.4], [7.2, 3.2, 1.8], "indigo")]),
        Bone("cape", "torso", [0, 22.4, 3], [C([-4.6, 12.4, 3.2], [9.2, 10, 0.7], "indigo@cape")]),
        Bone("skirt", "torso", [0, 13, 0], [C([-4, 3.2, -3.1], [8, 9.8, 0.7], "leather@apron"), *both([C([-4.9, 6.2, -2.4], [1, 6.6, 4.8], "indigo")]), *tails(2.6, 13)]),
        Bone("head", "torso", [0, 24, 0], [C([-4, 24.2, -4], [8, 8.2, 8], "skin"), C([-3.4, 32.2, -3.4], [6.8, 0.7, 6.8], "skin"), C([-4.3, 27, -4.3], [8.6, 1.6, 8.6], "leather"), C([-3.8, 26.4, -5.2], [7.6, 2.8, 1.3], "amber"), C([-1.4, 28.4, 3.8], [2.8, 0.8, 0.9], "leather")]),
        Bone("armR", "torso", [-6, 22.4, 0], sleeve), Bone("foreR", "armR", [-6, 17.4, 0], fore), Bone("hammer", "foreR", [-6, 12.1, 0], hammer),
        Bone("armL", "torso", [6, 22.4, 0], mirror(sleeve)), Bone("foreL", "armL", [6, 17.4, 0], mirror(fore)), Bone("ore", "foreL", [6.1, 13.4, -4], ore),
        *legs(0.1, 3.9, "indigo", "indigo"),
    ]
    ar, fr, al, fl = [-6, 0, 5], [-24, 0, 0], [-16, 0, -5], [-58, 0, 0]
    hm = {"rotation": {0.0: [6, 0, 0]}}
    turn = lambda t: {"rotation": {0.0: [0, 0, 0], t: [0, 360, 0]}, "position": {0.0: [0, 0, 0], t / 2: [0, 0.7, 0], t: [0, 0, 0]}}
    hold = dict(foreR=(fr, fr), foreL=(fl, [-62, 0, 0]), hammer=hm)
    anims = {
        "idle": loop(4.0, torso=([0, 0, 0], [1.5, 0, 0]), head=([4, 0, 0], [8, -10, 0]), armR=(ar, [-10, 0, 6]), armL=(al, [-19, 0, -6]), ore=turn(4.0), cape=([3, 0, 0], [6, 0, 0]), skirt=([0, 0, 0], [1.5, 0, 0]), **hold),
        "walk": walk(0.95, 28, 14, extra=dict(armR=([-18, 0, 5], [8, 0, 5]), armL=(al, [-22, 0, -5]), cape=([14, 0, 0], [20, 0, 0]), skirt=([-3, 0, 0], [-8, 0, 0]), **hold)),
        # Два удара молотом по руде на ладони
        "work": keys(1.6, armR={"rotation": {0.0: ar, 0.35: [-128, 0, 10], 0.5: [-50, 0, -22], 0.85: [-128, 0, 10], 1.0: [-50, 0, -22], 1.2: [-48, 0, -22], 1.6: ar}}, foreR={"rotation": {0.0: fr, 0.35: [-50, 0, 0], 0.5: [-16, 0, 0], 0.85: [-50, 0, 0], 1.0: [-16, 0, 0], 1.6: fr}},
                     armL={"rotation": {0.0: al, 0.3: [-26, 0, 8], 0.5: [-20, 0, 8], 0.8: [-26, 0, 8], 1.0: [-20, 0, 8], 1.6: al}}, foreL={"rotation": {0.0: fl, 0.3: [-50, 0, 0], 1.2: [-50, 0, 0], 1.6: fl}}, torso=[(0.35, [-4, -10, 0]), (0.5, [12, 8, 0]), (0.85, [-4, -10, 0]), (1.0, [12, 8, 0])], head=[(0.35, [10, 0, 0]), (1.2, [10, 0, 0])]),
        "attack": keys(0.8, armR={"rotation": {0.0: ar, 0.25: [-150, 0, 12], 0.4: [-46, 0, -10], 0.8: ar}}, foreR={"rotation": {0.0: fr, 0.25: [-46, 0, 0], 0.4: [-6, 0, 0], 0.8: fr}}, torso=[(0.25, [-8, -14, 0]), (0.4, [16, 14, 0])]),
        "hurt": keys(0.3, torso=[(0.08, [-12, 6, 0])], head=[(0.08, [-14, 0, 0])]),
        "death": fall(),
    }
    return "shadow_artisan", bones, anims, (3, 3), 128


# ===================== Анимации моделей автора =====================

def author_warrior():
    A = {"armR": "Right Arm", "armL": "Left Arm", "legR": "Right Leg", "legL": "Left Leg", "torso": "Body", "head": "Head", "root": "Waist"}
    # Голова, руки и корпус у этой модели — дети Waist, отдельной груди нет: наклон идёт всем телом
    idle = loop(4.0, **{"Right Arm": ([0, 0, 2], [-4, 0, 4]), "Left Arm": ([0, 0, -2], [3, 0, -4]), "Head": ([0, 0, 0], [-1, 4, 0]), "sword": ([0, 0, 0], [-6, 0, 0]),
                        "Waist": {"position": {0.0: [0, 0, 0], 2.0: [0, -0.25, 0], 4.0: [0, 0, 0]}}, "per_ar": ([0, 0, 0], [-3, 0, 0]), "back_ar": ([0, 0, 0], [4, 0, 0])})
    t = 0.9
    plates = {"rotation": {0.0: [-24, 0, 0], t / 4: [-6, 0, 0], t / 2: [-24, 0, 0], t * 3 / 4: [-6, 0, 0], t: [-24, 0, 0]}}
    go = loop(t, **{"Right Leg": ([30, 0, 0], [-30, 0, 0]), "Left Leg": ([-30, 0, 0], [30, 0, 0]), "Right Arm": ([-20, 0, 3], [16, 0, 3]), "Left Arm": ([26, 0, -3], [-26, 0, -3]),
                    "Waist": {"position": {0.0: [0, -0.3, 0], t / 4: [0, 0.4, 0], t / 2: [0, -0.3, 0], t * 3 / 4: [0, 0.4, 0], t: [0, -0.3, 0]}},
                    "Head": ([2, -3, 0], [2, 3, 0]), "sword": ([12, 0, 0], [-4, 0, 0]), "per_ar": plates,
                    "back_ar": {"rotation": {0.0: [20, 0, 0], t / 4: [8, 0, 0], t / 2: [20, 0, 0], t * 3 / 4: [8, 0, 0], t: [20, 0, 0]}}, "left_ar": ([0, 0, -10], [0, 0, -4]), "right_ar": ([0, 0, 4], [0, 0, 10])})
    anims = {
        "idle": idle, "walk": go,
        # Рубящий сверху и секущий сбоку: оба — 7-й тик
        "attack": keys(0.75, **{"Right Arm": [(0.2, [-158, 0, 16]), (0.35, [-38, 0, -22]), (0.48, [-30, 0, -22])], "sword": [(0.2, [34, 0, 0]), (0.35, [-18, 0, 0])], "Left Arm": [(0.2, [-24, 0, -20]), (0.35, [26, 0, -14])],
                                "Waist": [(0.2, [-6, -16, 0]), (0.35, [10, 18, 0])], "Head": [(0.35, [-8, -14, 0])], "Left Leg": [(0.35, [-22, 0, 0])], "Right Leg": [(0.35, [14, 0, 0])], "back_ar": [(0.35, [22, 0, 0])]}),
        "attack2": keys(0.75, **{"Right Arm": [(0.2, [-86, 58, 0]), (0.35, [-84, -56, 0]), (0.48, [-76, -62, 0])], "sword": [(0.2, [-20, 0, 0]), (0.35, [-34, 0, 0])], "Left Arm": [(0.2, [-30, 0, -10]), (0.35, [22, 0, -26])],
                                 "Waist": [(0.2, [0, 26, 0]), (0.35, [6, -28, 0])], "Head": [(0.2, [0, -20, 0]), (0.35, [0, 20, 0])], "Left Leg": [(0.35, [-16, 0, 0])], "Right Leg": [(0.35, [12, 0, 0])]}),
        "hurt": keys(0.3, **{"Waist": [(0.08, [-10, 6, 0])], "Head": [(0.08, [-12, 0, 0])]}),
        "death": keys(1.0, **{"Waist": {"position": {0.0: [0, 0, 0], 0.4: [0, -4, 0], 1.0: [0, -10, 2]}, "rotation": {0.0: [0, 0, 0], 0.4: [10, 0, 0], 1.0: [86, 0, 5]}}, "Right Leg": [(0.4, [-30, 0, 0]), (1.0, [4, 0, 4])], "Left Leg": [(0.4, [-36, 0, 0]), (1.0, [8, 0, -5])],
                              "Right Arm": [(0.4, [-20, 0, 14]), (1.0, [-140, 0, 26])], "Left Arm": [(0.4, [-16, 0, -12]), (1.0, [-24, 0, -34])], "Head": [(0.4, [24, 0, 0]), (1.0, [-12, 26, 0])]}),
    }
    return "warrior", anims


def author_mage():
    """Ливень, вращение посоха и залп автора остаются; покой, шаг, череп, урон и смерть — заново."""
    old = json.load(open(ROOT + "animations/mage.animation.json", encoding="utf8"))["animations"]
    t = 1.0
    anims = {k: old[k] for k in ("staff_spin", "atack_aue", "atack_aue_spin", "big_attack")}
    anims.update({
        "idle": loop(4.0, **{"Right Arm": ([-8, 0, 3], [-12, 0, 5]), "Left Arm": ([0, 0, -3], [-6, 0, -5]), "Head": ([0, 0, 0], [3, -5, 0]), "Waist": {"position": {0.0: [0, 0, 0], 2.0: [0, 0.4, 0], 4.0: [0, 0, 0]}}, "Body2": ([0, 0, 0], [-3, 0, 0]),
                            "block": {"rotation": {0.0: [0, 0, 0], 4.0: [0, 0, 360]}}}),
        "walk": loop(t, **{"Right Leg": ([26, 0, 0], [-26, 0, 0]), "Left Leg": ([-26, 0, 0], [26, 0, 0]), "Right Arm": ([-20, 0, 3], [-6, 0, 3]), "Left Arm": ([20, 0, -3], [-20, 0, -3]), "Head": ([2, -3, 0], [2, 3, 0]), "Body2": ([-14, 0, 0], [-22, 0, 0]),
                           "ShadowMag": {"position": {0.0: [0, 0, 0], t / 4: [0, 0.5, 0], t / 2: [0, 0, 0], t * 3 / 4: [0, 0.5, 0], t: [0, 0, 0]}}, "Waist": {"rotation": {0.0: [4, 0, 0], t: [4, 0, 0]}}}),
        # Череп срывается с руки на 6-м тике
        "attack_fire": keys(0.8, **{"Left Arm": [(0.18, [-60, 40, -30]), (0.3, [-92, -12, 0]), (0.5, [-88, -12, 0])], "Right Arm": [(0.18, [-30, 0, 14]), (0.3, [6, 0, 22])], "Waist": [(0.18, [-6, 18, 0]), (0.3, [8, -16, 0]), (0.5, [6, -14, 0])], "Head": [(0.3, [-4, 14, 0]), (0.5, [-4, 12, 0])], "Body2": [(0.3, [-20, 0, 0])]}),
        "hurt": keys(0.3, **{"Waist": [(0.08, [-10, -6, 0])], "Head": [(0.08, [-14, 0, 0])]}),
        "death": keys(1.0, **{"ShadowMag": {"position": {0.0: [0, 0, 0], 0.4: [0, -4, 0], 1.0: [0, -10, 2]}, "rotation": {0.0: [0, 0, 0], 0.4: [8, 0, 0], 1.0: [86, 0, -5]}}, "Right Leg": [(0.4, [-30, 0, 0]), (1.0, [6, 0, 4])], "Left Leg": [(0.4, [-34, 0, 0]), (1.0, [4, 0, -5])],
                              "Right Arm": [(0.4, [-30, 0, 10]), (1.0, [-120, 0, 30])], "Left Arm": [(0.4, [-16, 0, -12]), (1.0, [-24, 0, -34])], "Head": [(0.4, [24, 0, 0]), (1.0, [-12, -26, 0])]}),
    })
    return "mage", anims


def dump(path, data):
    json.dump(data, open(path, "w", encoding="utf8"), separators=(",", ":"))


def main(preview=None, only=()):
    shots = []
    for i, make in enumerate((healer, tank, artisan)):
        name, bones, anims, bounds, width = make()
        if only and name not in only:
            continue
        names = {b.name for b in bones}
        for k, a in anims.items():
            assert set(a["bones"]) <= names, (name, k, set(a["bones"]) - names)
        th = pack(bones, width)
        check_uv(bones, width, th)
        geo = geo_json(name, bones, width, th, bounds)
        dump(ROOT + f"geo/{name}.geo.json", geo)
        dump(ROOT + f"animations/{name}.animation.json", {"format_version": "1.8.0", "animations": anims})
        px, glow = paint.paint(bones, width, th, 8100 + i, faces)
        Image.fromarray(px).save(TEX + name + ".png", optimize=True)
        Image.fromarray(glow).save(TEX + name + "_glowmask.png", optimize=True)
        print(name, "костей", len(bones), "кубов", sum(len(b.cubes) for b in bones), f"текстура {width}x{th}")
        shots.append((geo["minecraft:geometry"][0], TEX + name + ".png", TEX + name + "_glowmask.png", ROOT + f"animations/{name}.animation.json", anims))
    for make, model in ((author_warrior, "shadow_warrior"), (author_mage, "shadow_mage")):
        name, anims = make()
        if only and name not in only:
            continue
        g = json.load(open(ROOT + f"geo/{model}.geo.json"))["minecraft:geometry"][0]
        names = {b["name"] for b in g["bones"]}
        for k, a in anims.items():
            assert set(a["bones"]) <= names, (name, k, set(a["bones"]) - names)
        dump(ROOT + f"animations/{name}.animation.json", {"format_version": "1.8.0", "animations": anims})
        shots.append((g, TEX + f"texture_{name}.png", None, ROOT + f"animations/{name}.animation.json", anims))
    if not preview:
        return
    rows = []
    for g, tex, glow, f, anims in shots:
        kw = {"glow": glow} if glow else {}
        k = 8
        row = [view.render(g, tex, view.pose(f, "idle", 0), y, p, k, **kw) for y, p in ((-32, 12), (0, 4), (-90, 4), (150, 14))]
        poses = [("walk", 0.0), ("attack", 0.2), ("attack", 0.4), ("attack2", 0.2), ("attack2", 0.35), ("attack_fire", 0.18), ("attack_fire", 0.3), ("heal", 0.45), ("bash", 0.45), ("work", 0.35), ("work", 0.5), ("death", 1.0)]
        row += [view.render(g, tex, view.pose(f, n, t), -40, 12, k * 0.8, **kw) for n, t in poses if n in anims]
        rows.append(view.row(row))
    w = max(s.width for s in rows)
    out = Image.new("RGBA", (w, sum(s.height + 8 for s in rows)), (104, 110, 122, 255))
    y = 0
    for s in rows:
        out.paste(s, (0, y))
        y += s.height + 8
    out.save(preview)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else None, sys.argv[2].split(",") if len(sys.argv) > 2 else ())
