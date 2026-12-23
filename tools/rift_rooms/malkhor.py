"""
Комнаты разлома Малкхора: сломанный двор Пустоты. Ничего ровного — стены кренятся, полы провалены,
острова висят над чёрным дном на цепях, пустота светит фиолетовым через трещины. Дно провалов
настоящее: упавший не гибнет, из каждого есть подъём.
"""
import math

from lib import (CHAIN, Template as Base, Theme, box, build, cylinder, disc, ellipsoid, entries, pillar_state, ramp, slab)

BR, TI, PA, CH = (f"moon_dark:void_{k}" for k in ("bricks", "tiles", "panel", "chiseled"))
PI = pillar_state("moon_dark:void_pillar")
INL, CR, LA, CO, GR, PE = (f"moon_dark:void_{k}" for k in ("inlay", "crystal", "lamp", "core", "grate", "pedestal"))
WALL = "moon_dark:void_bricks_wall"
BLK, PB, CPB = "minecraft:blackstone", "minecraft:polished_blackstone_bricks", "minecraft:cracked_polished_blackstone_bricks"
CRY, OBS, AME = "minecraft:crying_obsidian", "minecraft:obsidian", "minecraft:amethyst_block"
ABYSS = "minecraft:black_concrete"
GLASS = "minecraft:purple_stained_glass"

TH = Theme("malkhor", BR, PI, CH)


def Template(*a):
    return Base(TH, *a)


def ruin(t, y0=0, crack=0.035, abyss=None):
    """Битая кладка: пустотный кирпич, чернит, трещины плачущего обсидиана; на дне провала — чернота."""
    seams = [(t.rnd.uniform(0, 40), t.rnd.uniform(0.3, 0.9), t.rnd.uniform(-1, 1)) for _ in range(5)]

    def f(x, y, z, role):
        r = t.rnd.random()
        if role == "floor":
            if abyss is not None and y <= abyss:
                return ABYSS if r < 0.8 else OBS if r < 0.95 else CRY if r < 0.985 else CR
            return TI if r < 0.5 else BR if r < 0.7 else CPB if r < 0.85 else PB if r < 0.93 else INL if r < 0.985 else LA
        # Светящиеся швы: косые трещины по стенам
        for s, k, m in seams:
            if abs((x + z) * k + y * m - s) < 0.36 and r < 0.8:
                return CR if r < 0.3 else CRY
        if r < crack * (2 if role == "ceil" else 1.4):
            return LA if role == "ceil" or r < crack * 0.7 else CRY
        return BR if r < 0.55 else BLK if r < 0.72 else PB if r < 0.84 else CPB if r < 0.94 else OBS
    return f


def spike(t, x, z, y, h, up=True):
    """Кристалл: растёт из пола или свисает; остриё светится."""
    for k in range(h):
        yy = y + k if up else y - k
        t.put(x, yy, z, CR if k >= h - 2 else AME if k % 2 else OBS)


def island(t, cx, cz, r, top, mat=None):
    """Парящий остров: ровный верх, рваный низ, корни кристаллов."""
    for (x, z) in disc(cx, cz, r):
        if (x, z) not in t.interior:
            continue
        d = math.hypot(x - cx, z - cz)
        depth = max(1, round((r + 1 - d) * 0.8 + t.rnd.uniform(-0.4, 0.6)))
        for k in range(depth):
            y = top - k
            if y <= 0:
                break
            t.set(x, y, z, (mat(x, z) if mat else TI if t.rnd.random() < 0.6 else BR) if k == 0 else BLK if t.rnd.random() < 0.6 else OBS)
        if t.rnd.random() < 0.10 and top - depth > 2:
            t.put(x, top - depth, z, CR)


def walk(t, x0, z0, x1, z1, y, width=1, broken=0.0):
    """Мост по прямой: доски плит, края рваные, середина цела."""
    n = max(abs(x1 - x0), abs(z1 - z0))
    for k in range(n + 1):
        x, z = round(x0 + (x1 - x0) * k / n), round(z0 + (z1 - z0) * k / n)
        for dx in range(-width, width + 1):
            for dz in range(-width, width + 1):
                c = (x + dx, z + dz)
                edge = max(abs(dx), abs(dz)) == width
                if c in t.interior and not (edge and t.rnd.random() < broken) and t.get(c[0], y, c[1]) is None:
                    t.set(c[0], y, c[1], PA if edge else TI)


def climb(t, x, z, facing, y0, y1, width=1):
    """Осыпь-подъём со дна: ступени в блок, ведёт в сторону facing."""
    dx, dz = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}[facing]
    lx, lz = (1, 0) if dx == 0 else (0, 1)
    for k in range(y1 - y0 + 1):
        for s in range(-width, width + 1):
            cx, cz = x + dx * k + lx * s, z + dz * k + lz * s
            if (cx, cz) in t.interior:
                for y in range(1, y0 + k + 1):
                    if t.get(cx, y, cz) is None:
                        t.set(cx, y, cz, BLK if y < y0 + k else CPB)


def start_hall():
    t = Template("start_hall", 15, 11, 17, "start")
    doors = [(8, 1, 0, "north")]
    air = {p for p in ellipsoid(7, 1, 8, 6, 8, 7, 1) if (p[0] + p[1] * 2) % 11 or p[1] < 5} | entries(doors, 4)
    t.shell({p for p in air if p[1] < 10 and 0 < p[0] < 14}, ruin(t))
    t.set(7, 0, 8, LA)
    for (x, z, h) in ((3, 5, 3), (11, 12, 4), (4, 12, 2), (12, 7, 2)):
        spike(t, x, z, 1, h)
    t.anchor(7, 1, 8)
    t.door(*doors[0], TH.corridors)
    t.marker(7, 1, 12, "exit")
    t.marker(5, 1, 9, "kind:start")
    return t


def pawn(t, x, z, y, mat):
    for (dx, dz) in ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1)):
        t.put(x + dx, y, z + dz, mat)
    t.put(x, y + 1, z, PI if mat != AME else AME)
    t.put(x, y + 2, z, mat)
    t.put(x, y + 3, z, CR if mat != AME else CH)


def rook(t, x, z, y, mat, h=6):
    for yy in range(y, y + h):
        for dx in (-1, 0, 1):
            for dz in (-1, 0, 1):
                if yy == y or yy == y + h - 2 or (abs(dx) + abs(dz) < 2) or (yy == y + h - 1 and abs(dx) + abs(dz) == 2):
                    if yy == y + h - 1 and abs(dx) + abs(dz) != 2:
                        continue
                    t.put(x + dx, yy, z + dz, mat)


def broken_chess():
    """Расколотая доска: клетки 3 × 3 просели и вздыбились, половина фигур разбита, часть доски провалилась."""
    t = Template("broken_chess", 33, 18, 33, "combat")
    doors = [(16, 5, 0, "north"), (16, 5, 32, "south"), (0, 5, 16, "west")]
    air = box(1, 1, 1, 31, 15, 31)
    air = {(x, y, z) for x, y, z in air if y < 12 + 3 * math.sin(x * 0.35) * math.cos(z * 0.3) + 0.5}
    t.shell(air | entries(doors), ruin(t, abyss=0))
    lift = {}
    for i in range(10):
        for j in range(10):
            r = t.rnd.random()
            lift[(i, j)] = 0 if 4 <= i <= 5 or 4 <= j <= 5 else 1 if r < 0.25 else -1 if r < 0.4 else 0
    holes = {(1, 1), (1, 2), (2, 2), (7, 7), (8, 7), (8, 8), (7, 1), (8, 2), (1, 8)}
    for x in range(1, 32):
        for z in range(1, 32):
            i, j = min(9, (x - 1) // 3), min(9, (z - 1) // 3)
            if (i, j) in holes:
                continue
            y = 4 + lift[(i, j)]
            dark = (i + j) % 2
            t.set(x, y, z, (TI if t.rnd.random() < 0.9 else CRY) if dark else (AME if t.rnd.random() < 0.8 else "minecraft:purpur_block"))
            for yy in range(1, y):
                t.set(x, yy, z, BLK if t.rnd.random() < 0.7 else OBS)
    # Провалы: чёрное дно, вдоль края осыпь ступенями наверх
    for i, j in holes:
        x, z = 1 + i * 3, 1 + j * 3
        for k, (dx, dz) in enumerate(((0, 0), (1, 0), (2, 0), (2, 1))):
            for y in range(1, k + 2):
                t.set(x + dx, y, z + dz, CPB if y == k + 1 else BLK)
    pawn(t, 11, 5, 5, CH)
    pawn(t, 26, 14, 5, AME)
    pawn(t, 6, 17, 5, CH)
    rook(t, 5, 13, 5, AME)
    rook(t, 27, 20, 5, PB, 7)
    # Опрокинутый король: лежит поперёк доски
    for k in range(8):
        for (dy, dz) in ((0, 0), (1, 0), (0, 1), (1, 1)):
            t.put(18 + k, 5 + dy, 22 + dz, CH if k in (0, 6) else PB)
    t.put(26, 5, 22, CR)
    t.put(26, 6, 22, CR)
    for d in doors:
        t.door(*d, TH.corridors)
    t.seal(BLK)
    t.marker(13, 5, 28, "kind:combat")
    t.mobs([(16, 5, 8), (12, 5, 12), (20, 5, 12), (16, 5, 16), (12, 5, 20), (16, 5, 24), (8, 5, 14), (24, 5, 17), (22, 5, 9), (10, 5, 27), (28, 5, 11), (20, 5, 28)])
    return t


def islands():
    """Острова над чернотой: рваные мосты, цепи к своду, со дна две осыпи наверх."""
    t = Template("islands", 37, 22, 33, "combat")
    doors = [(18, 8, 0, "north"), (0, 8, 20, "west"), (36, 8, 12, "east")]
    air = ellipsoid(18, 9, 16, 17, 11, 15, 1) | cylinder(18, 16, 13, 1, 6)
    air = {p for p in air if 0 < p[0] < 36 and 0 < p[2] < 32 and p[1] < 21} | entries(doors, 4)
    t.shell(air, ruin(t, abyss=2))
    top = 7
    isles = [(18, 4, 4), (6, 20, 4), (30, 12, 4), (18, 16, 5), (25, 24, 4), (12, 26, 3)]
    for (x, z, r) in isles:
        island(t, x, z, r, top)
    for a, b in ((0, 3), (1, 3), (2, 3), (3, 4), (1, 5), (2, 4)):
        walk(t, isles[a][0], isles[a][1], isles[b][0], isles[b][1], top, 1, 0.3)
    climb(t, 17, 21, "west", 1, 7)
    climb(t, 20, 9, "east", 1, 7)
    for (x, z) in ((16, 2), (21, 5), (4, 18), (8, 22), (28, 14), (33, 10), (14, 13), (22, 19), (27, 26), (23, 27), (10, 27)):
        for y in range(top + 1, 21):
            t.put(x, y, z, CHAIN)
    for (x, z, h) in ((14, 9, 4), (22, 11, 3), (10, 12, 5), (27, 18, 4), (18, 25, 3)):
        spike(t, x, z, 1, h)
    t.set(18, top, 16, LA)
    spike(t, 18, 19, 8, 4)
    for d in doors:
        t.door(*d, TH.corridors)
    t.seal(BLK)
    t.marker(16, 8, 18, "kind:combat")
    t.mobs([(18, 8, 14), (20, 8, 17), (16, 8, 16), (25, 8, 24), (24, 8, 23), (12, 8, 26), (6, 8, 21), (30, 8, 12), (29, 8, 11), (19, 8, 5), (18, 1, 21), (12, 1, 15)])
    return t


def spiral_hall():
    """Улитка: стены закручены к глазу посередине, обойти можно только по кругу."""
    t = Template("spiral_hall", 31, 13, 31, "combat")
    c = 15
    doors = [(c, 1, 0, "north"), (0, 1, c, "west"), (30, 1, c, "east")]
    t.shell(cylinder(c, c, 14, 1, 7) | ellipsoid(c, 7, c, 14, 4, 14, 7) | entries(doors), ruin(t))
    for k in range(700):
        turn = k / 700 * 2.1
        r = 3.2 + turn * 3.9
        if r > 11.2:
            break
        a = turn * math.tau + 0.9
        x, z = round(c + math.cos(a) * r), round(c + math.sin(a) * r)
        h = 4 + round(1.6 * math.sin(k * 0.05))
        for y in range(1, h + 1):
            t.put(x, y, z, LA if y == h and k % 60 == 0 else CRY if t.rnd.random() < 0.06 else PI if k % 45 == 0 else BR if t.rnd.random() < 0.7 else CPB)
    for (x, z) in disc(c, c, 2):
        t.set(x, 0, z, CR if (x, z) != (c, c) else CO)
    for y in range(6, 12):
        t.put(c, y, c, CO if y == 6 else CHAIN)
    for (x, z) in disc(c, c, 14):
        if t.rnd.random() < 0.05:
            spike(t, x, z, 10, 1 + t.rnd.randrange(3), up=False)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(c + 4, 1, 2, "kind:combat")
    t.mobs([(c, 1, c + 1), (c + 3, 1, c), (c, 1, 8), (22, 1, c), (c, 1, 23), (7, 1, c), (4, 1, 21), (25, 1, 22), (26, 1, 8), (9, 1, 5), (c, 1, 28)])
    return t


def leaning_nave():
    """Кренящийся неф: весь зал перекошен, колонны сломаны, одна лежит поперёк."""
    t = Template("leaning_nave", 29, 17, 39, "combat")
    doors = [(14, 1, 0, "north"), (14, 1, 38, "south"), (28, 1, 25, "east")]
    air = set()

    def lean(z):
        return math.sin(math.pi * z / 38)
    for z in range(1, 38):
        sway = 2.5 * math.sin(2 * math.pi * z / 38)
        for y in range(1, 15):
            mid = 14 + sway + lean(z) * y * 0.45
            half = 7.5 - max(0, y - 8) * 0.9
            for x in range(1, 28):
                if abs(x - mid) <= half:
                    air.add((x, y, z))
    air |= entries(doors, 9)
    t.shell(air, ruin(t))
    for z in range(5, 36, 5):
        for s in (-4, 4):
            base = 14 + 2.5 * math.sin(2 * math.pi * z / 38)
            h = 12 if (z + s) % 3 else 3 + t.rnd.randrange(3)
            if (z, s) == (20, 4):
                continue
            for y in range(1, h):
                x = round(base + s + lean(z) * y * 0.45)
                t.put(x, y, z, CH if y == 1 or (h < 8 and y == h - 1) else PI)
    for x in range(12, 21):
        t.put(x, 1, 20 + (x - 12) // 4, pillar_state("moon_dark:void_pillar", "x"))
    for z in range(9, 34, 8):
        x = round(14 + 2.5 * math.sin(2 * math.pi * z / 38) + lean(z) * 11 * 0.45)
        for y in range(9, 14):
            t.put(x, y, z, CHAIN)
        t.put(x, 8, z, LA)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(12, 1, 3, "kind:combat")
    t.mobs([(14, 1, 8), (17, 1, 12), (12, 1, 14), (16, 1, 17), (10, 1, 18), (14, 1, 24), (10, 1, 27), (16, 1, 30), (12, 1, 33), (20, 1, 25), (14, 1, 35)])
    return t


def geode():
    """Жеода: шар из аметиста, кристаллы со всех сторон к середине."""
    t = Template("geode", 29, 19, 27, "combat")
    doors = [(14, 1, 26, "south"), (0, 1, 13, "west")]
    air = {p for p in ellipsoid(14, 5, 13, 13, 12, 12, 1) if p[1] < 18} | entries(doors, 9)

    def crust(x, y, z, role):
        r = t.rnd.random()
        if role == "floor":
            return AME if r < 0.45 else CR if r < 0.52 else TI if r < 0.8 else "minecraft:purpur_block"
        return AME if r < 0.5 else CR if r < 0.6 else OBS if r < 0.8 else BLK
    t.shell(air, crust)
    for i in range(26):
        a = t.rnd.uniform(0, math.tau)
        r = t.rnd.uniform(6.5, 10.5)
        x, z = round(14 + math.cos(a) * r), round(13 + math.sin(a) * r)
        if abs(x - 14) < 3 and z > 13 or abs(z - 13) < 3 and x < 14:
            continue
        up = i % 3 > 0
        tip = 1 if up else max((y for (xx, y, zz) in air if (xx, zz) == (x, z)), default=1)
        spike(t, x, z, tip, t.rnd.randint(2, 6), up)
    for (x, y, z) in ellipsoid(14, 11, 13, 2, 2, 2):
        t.put(x, y, z, CR if (x + y + z) % 3 else LA)
    for y in range(14, 18):
        t.put(14, y, 13, CHAIN)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(11, 1, 21, "kind:combat")
    t.mobs([(14, 1, 13), (10, 1, 13), (18, 1, 13), (14, 1, 8), (14, 1, 18), (18, 1, 17), (10, 1, 9), (18, 1, 8), (7, 1, 13)])
    return t


def inverted_tower():
    """Перевёрнутая башня: на потолке тот же зал вверх ногами, между ними — лестница по стенам."""
    t = Template("inverted_tower", 21, 30, 21, "combat")
    c = 10
    doors = [(c, 1, 20, "south"), (0, 9, c, "west"), (20, 18, c, "east")]
    t.shell(box(1, 1, 1, 19, 27, 19) | entries(doors, 2), ruin(t))

    def height(turn):
        marks = ((0.0, 0), (0.08, 0), (0.21, 8), (0.30, 8), (0.69, 17), (0.80, 17))
        for (a0, h0), (a1, h1) in zip(marks, marks[1:]):
            if a0 <= turn <= a1:
                return h0 + (h1 - h0) * (turn - a0) / (a1 - a0)
        return None

    def h(a):
        v = height((a - 0.5) % 1)
        return [] if v is None or v < 1 else [int(v + 0.001)]
    ramp(t, c, c, 7, 9, h, lambda x, y, z: TI if t.rnd.random() < 0.6 else CPB, square=True, under=BLK)
    # Низ и его отражение на потолке
    for (x, z) in ((6, 6), (14, 6), (6, 14), (14, 14)):
        for k in range(4 + (x + z) % 5):
            t.put(x, 1 + k, z, CH if k == 0 else PI)
            t.put(x, 27 - k, z, CH if k == 0 else PI)
        t.put(x, 27 - 4 - (x + z) % 5, z, LA)
    for (x, z) in disc(c, c, 3):
        t.put(x, 27, z, TI if (x + z) % 2 else AME)
        t.set(x, 0, z, TI if (x + z) % 2 else AME)
    pawn(t, c, c, 1, CH)
    for dy, mat in enumerate((CH, PI, CH, CR)):
        t.put(c, 26 - dy, c, mat)
    for y in range(9, 21):
        t.put(c, y, c, CHAIN)
    t.put(c, 8, c, LA)
    for (y, x, z) in ((7, 0, 4), (13, 0, 14), (15, 20, 5), (20, 7, 0), (22, 13, 20), (6, 20, 15)):
        for k in range(3):
            t.set(x, y + k, z, GLASS)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(c + 3, 1, 17, "kind:combat")
    t.mobs([(c, 1, 6), (6, 1, c), (13, 1, c), (c, 1, 15), (12, 1, 13), (8, 1, 13), (2, 9, c), (2, 13, 2), (18, 18, c)])
    return t


def canyon():
    """Разлом-ущелье: извилистая щель, расширяется кверху, поперёк — застрявшие глыбы."""
    t = Template("canyon", 31, 18, 37, "combat")
    doors = [(9, 1, 0, "north"), (21, 1, 36, "south"), (0, 1, 22, "west")]
    air = set()

    def mid(z):
        return 15 - 6 * math.cos(math.pi * z / 36) + 4 * math.sin(2 * math.pi * z / 36) * 1.2
    for z in range(1, 36):
        for y in range(1, 16):
            half = 3.6 + 0.35 * y + 1.0 * math.sin(z * 0.9 + y * 0.7) - max(0, y - 11) * 1.4
            for x in range(1, 30):
                if abs(x - mid(z) - math.sin(y * 0.5) * 0.8) <= half:
                    air.add((x, y, z))
    air |= entries([doors[0], doors[1]], 5) | entries([doors[2]], 14)
    t.shell(air, ruin(t, crack=0.05))
    for i, (z, y) in enumerate(((7, 8), (14, 10), (20, 7), (28, 9))):
        for x in range(1, 30):
            for w in (0, 1):
                t.put(x, y + round(math.sin(x * 0.4)) + w, z + (x // 6) % 2, BLK if t.rnd.random() < 0.6 else OBS)
    for z in range(4, 34, 3):
        x = round(mid(z) + (3 if z % 2 else -3))
        if (x, z) == (9, 4):
            continue
        spike(t, x, z, 1, 1 + t.rnd.randrange(3))
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(9, 1, 4, "kind:combat")
    t.mobs([(round(mid(z)) + s, 1, z) for z, s in ((7, 0), (10, 1), (13, -1), (16, 0), (19, 1), (22, -1), (25, 0), (28, 1), (31, -1), (33, 0))])
    return t


def vault():
    """Око: на стене огромный глаз пустоты смотрит на два ларца."""
    t = Template("vault", 15, 12, 15, "vault")
    doors = [(7, 1, 14, "south")]
    t.shell(box(1, 1, 2, 13, 9, 13) | box(3, 2, 1, 11, 8, 1) | entries(doors), ruin(t))
    for x in range(1, 14):
        for y in range(1, 10):
            e = ((x - 7) / 5.5) ** 2 + ((y - 5) / 3.2) ** 2
            if e <= 1.02:
                d = math.hypot(x - 7, y - 5)
                t.set(x, y, 0, CO if d < 0.5 else OBS if d < 1.5 else CR if d < 2.6 else AME if e < 0.7 else CH)
    for (x, z) in ((2, 11), (12, 11)):
        spike(t, x, z, 1, 4)
    for (x, z) in ((2, 3), (12, 3)):
        spike(t, x, z, 9, 4, up=False)
    t.set(7, 0, 7, LA)
    t.door(*doors[0], TH.corridors)
    t.marker(4, 1, 4, "chest")
    t.marker(10, 1, 4, "chest")
    t.marker(5, 1, 12, "kind:vault")
    t.mobs([(5, 1, 7), (9, 1, 7), (7, 1, 9), (7, 1, 5)])
    return t


def boss_throne():
    """Трон Пустоты: остров посреди провала, над ним кольцо-око, на севере разбитая лестница к трону."""
    t = Template("boss_throne", 43, 28, 43, "boss")
    c = 21
    doors = [(c, 7, 42, "south")]
    t.shell(cylinder(c, c, 20, 1, 12) | ellipsoid(c, 12, c, 20, 14, 20, 12) | entries(doors), ruin(t, abyss=1))
    top = 6

    def board(x, z):
        d = math.hypot(x - c, z - c)
        a = (math.atan2(z - c, x - c) + d * 0.18) / math.tau * 6  # закрученные лучи
        if d < 1.5:
            return CO
        if abs(a - round(a)) * math.tau * d / 6 < 0.7:
            return CR if round(d) % 4 == 0 else AME
        return INL if round(d) == 9 else TI if t.rnd.random() < 0.8 else CPB
    for (x, z) in disc(c, c, 13):
        d = math.hypot(x - c, z - c)
        if d > 12 and t.rnd.random() < 0.3:
            continue
        t.set(x, top, z, board(x, z))
        for k in range(1, max(1, min(top, round((14 - d) * 0.6)))):
            t.set(x, top - k, z, BLK if t.rnd.random() < 0.7 else OBS)
    walk(t, c, 34, c, 41, top, 2, 0.15)
    # Лестница к трону и сам трон
    for k in range(4):
        for x in range(c - 4 + (k > 2), c + 5 - (k > 1)):
            for z in range(1, 10 - k * 2 + 1):
                if (x, z) in t.interior:
                    for y in range(max(1, top + k - 2), top + k + 1):
                        t.set(x, y, z, CH if z == 10 - k * 2 and y == top + k else PB if t.rnd.random() < 0.7 else CPB)
    for x in range(c - 2, c + 3):
        for y in range(10, 18):
            if (x, 2) in t.interior and not (abs(x - c) == 2 and y > 15):
                t.put(x, y, 2, CR if x == c and y > 11 else OBS if abs(x - c) == 1 else CH)
    # Кольцо-око под сводом: наклонено
    for i in range(160):
        a = math.tau * i / 160
        for r, mat in ((8, OBS), (7, CR)):
            x, z = round(c + math.cos(a) * r), round(c + math.sin(a) * r)
            t.put(x, 19 + round(math.cos(a) * 2), z, mat)
    for (x, y, z) in ellipsoid(c, 19, c, 2, 2, 2):
        t.put(x, y, z, CO if (x + y + z) % 2 else LA)
    # Кренящиеся обелиски из бездны и мелкие обломки в воздухе
    for i in range(7):
        a = math.tau * (i + 0.5) / 7 + math.pi / 2
        x0, z0 = c + math.cos(a) * 16.5, c + math.sin(a) * 16.5
        for y in range(1, 15):
            x, z = round(x0 - math.cos(a) * y * 0.14), round(z0 - math.sin(a) * y * 0.14)
            for dx in (0, 1):
                t.put(x + dx, y, z, CR if y > 12 else CRY if t.rnd.random() < 0.12 else PI if dx else OBS)
    for i in range(14):
        a, r, y = t.rnd.uniform(0, math.tau), t.rnd.uniform(6, 18), t.rnd.randint(13, 18)
        x, z = round(c + math.cos(a) * r), round(c + math.sin(a) * r)
        for (dx, dy, dz) in ((0, 0, 0), (1, 0, 0), (0, 0, 1), (0, 1, 0), (0, -1, 0)):
            t.put(x + dx, y + dy, z + dz, BLK if dy < 1 else TI)
    # Подъёмы со дна: с запада и востока
    climb(t, c - 18, c, "east", 1, 6, 1)
    climb(t, c + 18, c, "west", 1, 6, 1)
    t.door(*doors[0], TH.corridors)
    t.seal(BLK)
    t.marker(c + 3, top + 1, 31, "kind:boss")
    t.marker(c, top + 1, 14, "boss")
    t.marker(c, top + 1, 38, "exit")
    for (x, z) in ((c - 3, 3), (c + 3, 3), (c - 3, 4), (c + 3, 4)):
        y = next(y for y in range(top + 5, 1, -1) if t.stands(x, y, z))
        t.marker(x, y, z, "chest")
    t.mobs([(12, 7, c), (30, 7, c), (15, 7, 28), (27, 7, 28), (15, 7, 14), (27, 7, 14), (c, 7, 28), (c, 1, 37), (6, 1, 27)])
    return t


# ===================== Переходы =====================

def crack(name, w, h, d, doors, path, width=1.6, extra=None):
    """Трещина: ход по ломаной, стены рваные, местами окна в фиолетовое."""
    t = Template(name, w, h, d, "passage")
    air = set()
    for (ax, az), (bx, bz) in zip(path, path[1:]):
        n = max(1, int(max(abs(bx - ax), abs(bz - az)) * 3))
        for k in range(n + 1):
            px, pz = ax + (bx - ax) * k / n, az + (bz - az) * k / n
            for x in range(1, w - 1):
                for z in range(1, d - 1):
                    dist = math.hypot(x - px, z - pz)
                    if dist <= width:
                        top = min(h - 2, 5 + (x * 7 + z * 5) % 3 - (dist > 1))
                        air |= {(x, y, z) for y in range(1, top + 1)}
    t.shell(air | entries(doors, 2), ruin(t, crack=0.07))
    if extra:
        extra(t)
    for dd in doors:
        t.door(*dd, TH.rooms)
    m = path[len(path) // 2]
    t.marker(round(m[0]), 1, round(m[1]), "kind:passage")
    return t


def corridor_straight():
    """Проход со сдвигом: вход и выход не на одной оси."""
    return crack("corridor_straight", 9, 9, 12, [(3, 1, 0, "north"), (5, 1, 11, "south")], [(3, 1), (3, 4), (5, 7), (5, 10)])


def corridor_long():
    return crack("corridor_long", 11, 9, 22, [(3, 1, 0, "north"), (7, 1, 21, "south")], [(3, 1), (3, 5), (7, 8), (3.5, 13), (7, 17), (7, 20)])


def corridor_hook():
    return crack("corridor_hook", 12, 9, 13, [(3, 1, 12, "south"), (11, 1, 4, "east")], [(3, 11), (3, 8), (6, 7), (6, 4), (10, 4)])


def corridor_t():
    t = Template("corridor_t", 17, 9, 12, "passage")
    doors = [(9, 1, 11, "south"), (0, 1, 3, "west"), (16, 1, 5, "east")]
    air = set()
    for x in range(1, 16):
        mid = 3 + 2 * x / 16
        air |= {(x, y, z) for z in range(1, 11) for y in range(1, 6 + (x * 5 + z) % 3 - 1) if abs(z - mid) <= 1.7}
    air |= {(x, y, z) for z in range(4, 11) for x in range(7, 12) for y in range(1, 6 - (abs(x - 9) == 2))}
    t.shell(air | entries(doors, 2), ruin(t, crack=0.07))
    for dd in doors:
        t.door(*dd, TH.rooms)
    t.marker(9, 1, 6, "kind:passage")
    return t


def corridor_cross():
    """Разрыв: четыре хода сходятся у парящего осколка."""
    t = Template("corridor_cross", 17, 11, 17, "passage")
    doors = [(7, 1, 0, "north"), (9, 1, 16, "south"), (0, 1, 9, "west"), (16, 1, 7, "east")]
    air = ellipsoid(8, 1, 8, 5, 8, 5, 1) | entries(doors, 6)
    t.shell({p for p in air if p[1] < 10}, ruin(t, crack=0.06))
    for (x, y, z) in ellipsoid(8, 6, 8, 1, 1, 1):
        t.put(x, y, z, CR if (x + y + z) % 2 else LA)
    for d in doors:
        t.door(*d, TH.rooms)
    t.marker(8, 1, 8, "kind:passage")
    return t


def corridor_stairs():
    """Обвалившаяся лестница: ступени вразнобой, потолок косой."""
    t = Template("corridor_stairs", 9, 16, 18, "passage")
    doors = [(3, 1, 17, "south"), (5, 7, 0, "north")]

    def floor(x, z):
        k = max(0, min(6, 14 - z))
        return k
    air = set()
    for z in range(1, 17):
        mid = 3 + 2 * max(0, min(1, (14 - z) / 9))
        for x in range(1, 8):
            if abs(x - mid) <= 2.1:
                b = floor(x, z)
                air |= {(x, y, z) for y in range(b + 1, b + 6 + (x + z) % 3)}
    t.shell(air | entries(doors, 2), ruin(t, crack=0.06))
    for d in doors:
        t.door(*d, TH.rooms)
    t.marker(5, 7, 4, "kind:passage")
    return t


def corridor_shards():
    """Осколки моста над пустотой: плиты вразнобой, держатся рядом друг с другом."""
    t = Template("corridor_shards", 11, 10, 21, "passage")
    t.open = True
    t.interior = {(x, z) for x in range(2, 9) for z in range(1, 20)}
    for z in range(0, 21):
        shift = round(1.4 * math.sin(z * 0.75)) if 2 < z < 18 else 0
        y = 1 if 5 <= z <= 8 or 13 <= z <= 15 else 0
        for x in range(5 - 2 + shift, 5 + 3 + shift):
            edge = abs(x - 5 - shift) == 2
            if edge and 1 < z < 19 and t.rnd.random() < 0.3:
                continue
            t.set(x, y, z, PA if edge else TI if t.rnd.random() < 0.8 else CPB)
            if y:
                t.set(x, 0, z, BLK)
        if z % 5 == 2:
            for x in (5 - 3 + shift, 5 + 3 + shift):
                for yy in range(0, 3 + z % 3):
                    t.set(x, yy, z, LA if yy == 2 + z % 3 else WALL if yy > y else BLK)
    for (x, y, z) in ((1, 5, 4), (9, 7, 9), (1, 7, 14), (9, 4, 17)):
        t.set(x, y, z, OBS)
        t.set(x, y + 1, z, CR)
    for z in (0, 20):
        for x in range(1, 10):
            for y in range(0, 7 - (x * 3 + z) % 2):
                t.set(x, y, z, BR if (x + y) % 3 else BLK)
    t.door(5, 1, 0, "north", TH.rooms)
    t.door(5, 1, 20, "south", TH.rooms)
    t.marker(5, 1, 10, "kind:passage")
    return t


ROOMS = [(broken_chess, 3), (islands, 3), (spiral_hall, 2), (leaning_nave, 3), (geode, 2), (inverted_tower, 2), (canyon, 2), (vault, 2)]
CORRIDORS = [(corridor_straight, 3), (corridor_long, 2), (corridor_hook, 3), (corridor_t, 2), (corridor_cross, 1), (corridor_stairs, 2), (corridor_shards, 2)]


def main(root):
    return build(root, TH, start_hall, boss_throne, ROOMS, CORRIDORS)
