"""
Комнаты разлома Аскадара: гнездо звёздных драконов. Круглые залы под куполами ночного неба, золото и
песчаник внизу, звёзды наверху, драконьи кости и кладки.
"""
import math

from lib import (CHAIN, Template as Base, Theme, box, build, cylinder, disc, ellipsoid, entries, pillar_state, ramp, slab, stairs, wild)

BR, TI, PA, CH = (f"moon_dark:star_{k}" for k in ("bricks", "tiles", "panel", "chiseled"))
PI = pillar_state("moon_dark:star_pillar")
INL, CR, LA, CO, GR, PE = (f"moon_dark:star_{k}" for k in ("inlay", "crystal", "lamp", "core", "grate", "pedestal"))
SAND, CUT, CHS = "minecraft:smooth_sandstone", "minecraft:cut_sandstone", "minecraft:chiseled_sandstone"
AU, RAW = "minecraft:gold_block", "minecraft:raw_gold_block"
BONE = "minecraft:bone_block"
ROD = "minecraft:end_rod[facing=up]"
GLASS = "minecraft:blue_stained_glass"
SSTAIR = "minecraft:smooth_sandstone_stairs"
SSLAB = "minecraft:smooth_sandstone_slab"

TH = Theme("askadar", BR, PI, AU)


def Template(*a):
    return Base(TH, *a)


def night(t):
    """Ночное небо: россыпь звёзд по синей плитке."""
    r = t.rnd.random()
    return LA if r < 0.035 else CR if r < 0.065 else CH if r < 0.11 else BR if r < 0.3 else TI


def paint(t, cx, cz, base, sky, rays=8, ring=4):
    """Пол — солнечный круг: кольца и лучи; низ стен песчаник с колоннами, пояс золота, выше — звёзды."""
    def f(x, y, z, role):
        d = math.hypot(x - cx, z - cz)
        a = math.atan2(z - cz, x - cx) / math.tau * rays
        if role == "floor":
            if d > 2 and round(d) % (ring * 2) == 0:
                return AU
            if d > 1.5 and abs(a - round(a)) * math.tau * d / rays < 0.55:
                return INL if round(d) % 3 == 0 else TI
            return CUT if round(d) % ring == 0 else SAND
        if y >= sky:
            return night(t)
        if y == sky - 1:
            return AU
        if role == "ceil":
            return TI
        column = abs(a * 2 - round(a * 2)) * math.tau * d / rays / 2 < 0.7
        if column:
            return PI
        return CHS if y == base + 1 else CUT if y <= base + 3 else SAND
    return f


def column(t, x, z, y0, y1):
    """Звёздная колонна: золотая база и капитель."""
    for y in range(y0, y1 + 1):
        t.set(x, y, z, AU if y in (y0, y1) else PI)


def egg(t, x, y, z):
    """Звёздное яйцо в гнезде."""
    t.put(x, y, z, CR)
    t.put(x, y + 1, z, ROD)


def nest(t, cx, cz, y, r):
    """Гнездо: вал из самородного золота и песчаника с разрывом для подхода, внутри яйца."""
    for (x, z) in disc(cx, cz, r):
        d = math.hypot(x - cx, z - cz)
        if d > r - 0.8 and not (abs(x - cx) <= 1 and z > cz):
            t.put(x, y, z, RAW if t.rnd.random() < 0.4 else CUT)
        elif d <= r - 0.8:
            t.set(x, y - 1, z, RAW if t.rnd.random() < 0.3 else AU if t.rnd.random() < 0.2 else CUT)
    egg(t, cx, y, cz - 1)
    egg(t, cx - 2, y, cz)
    egg(t, cx + 2, y, cz)


def rib(t, x0, z0, y, span, height, axis="x"):
    """Драконье ребро: костяная арка."""
    for k in range(-span, span + 1):
        h = round(height * math.sqrt(max(0, 1 - (k / (span + 0.3)) ** 2)))
        nxt = round(height * math.sqrt(max(0, 1 - ((abs(k) + 1) / (span + 0.3)) ** 2)))
        for yy in range(min(nxt, h - 1) if abs(k) < span else 0, h + 1):
            x, z = (x0 + k, z0) if axis == "x" else (x0, z0 + k)
            t.put(x, y + yy, z, pillar_state(BONE, "y" if h - nxt > 1 or abs(k) == span else axis))


def start_hall():
    t = Template("start_hall", 17, 12, 17, "start")
    c = 8
    doors = [(c, 1, 0, "north")]
    t.shell(cylinder(c, c, 7, 1, 4) | ellipsoid(c, 4, c, 7, 6, 7, 4) | entries(doors), paint(t, c, c, 0, 5, 8, 3))
    t.set(c, 0, c, LA)
    for (x, z) in ((3, 5), (13, 5), (3, 11), (13, 11)):
        t.put(x, 1, z, PE)
        t.put(x, 2, z, CR)
    t.anchor(c, 1, c)
    t.door(c, 1, 0, "north", TH.corridors)
    t.marker(c, 1, 13, "exit")
    t.marker(c - 3, 1, 10, "kind:start")
    return t


def observatory():
    """Обсерватория: купол со звёздами, в центре модель светил — солнце и планеты на кольцах."""
    t = Template("observatory", 33, 19, 33, "combat")
    c = 16
    doors = [(c, 1, 0, "north"), (c, 1, 32, "south"), (0, 1, c, "west"), (32, 1, c, "east")]
    t.shell(cylinder(c, c, 15, 1, 5) | ellipsoid(c, 5, c, 15, 12, 15, 5) | entries(doors), paint(t, c, c, 0, 6, 12, 4))
    for i in range(8):
        a = math.tau * (i + 0.5) / 8
        x, z = round(c + math.cos(a) * 11), round(c + math.sin(a) * 11)
        column(t, x, z, 1, 6)
        t.set(x, 7, z, CR)
    # Постамент и светило, кольца орбит
    for (x, z) in disc(c, c, 3):
        t.set(x, 1, z, AU if math.hypot(x - c, z - c) > 2.6 else TI)
    t.fill(c, 2, c, c, 5, c, PI)
    for dx, dy, dz in ((0, 0, 0), (1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, 1, 0), (0, -1, 0)):
        t.set(c + dx, 8 + dy, c + dz, CO if dx or dy or dz else LA)
    t.set(c, 6, c, CHAIN)
    for y in range(10, 17):
        t.put(c, y, c, CHAIN)
    for r, y, planets in ((5, 8, (0.1, 0.62)), (8, 9, (0.35, 0.8, 0.02))):
        for (x, z) in disc(c, c, r) - disc(c, c, r - 1):
            t.put(x, y, z, slab("moon_dark:star_tiles_slab", "top"))
        for p in planets:
            x, z = round(c + math.cos(p * math.tau) * r), round(c + math.sin(p * math.tau) * r)
            t.set(x, y, z, CR)
            t.set(x, y + 1, z, CR)
    for a in range(4):
        for k in range(2, 8):
            dx, dz = ((1, 0), (0, 1), (-1, 0), (0, -1))[a]
            t.put(c + dx * k, 8, c + dz * k, GR)
    t.door(*doors[0], TH.corridors)
    t.door(*doors[1], TH.corridors)
    t.door(*doors[2], TH.corridors)
    t.door(*doors[3], TH.corridors)
    t.marker(5, 1, 10, "kind:combat")
    t.mobs([(c, 1, 8), (c, 1, 24), (8, 1, c), (24, 1, c), (10, 1, 10), (22, 1, 22), (10, 1, 22), (22, 1, 10), (6, 1, 20), (26, 1, 12), (12, 1, 27), (20, 1, 5)])
    return t


def dragon_nest():
    """Гнездовье: три слившихся купола разной высоты, валы гнёзд, рёбра и хребет дракона."""
    t = Template("dragon_nest", 35, 17, 29, "combat")
    doors = [(10, 1, 28, "south"), (34, 1, 15, "east"), (0, 1, 13, "west")]
    air = (ellipsoid(11, 1, 14, 10, 14, 13, 1) | ellipsoid(24, 1, 16, 9, 11, 11, 1) | ellipsoid(20, 1, 9, 9, 8, 8, 1) | entries(doors, 8))
    air = {p for p in air if 0 < p[0] < 34 and 0 < p[2] < 28 and p[1] < 16}

    def cave(x, y, z, role):
        r = t.rnd.random()
        if role == "floor":
            return RAW if r < 0.05 else CUT if r < 0.25 else "minecraft:sandstone" if r < 0.5 else SAND
        if y > 6:
            return night(t)
        return BONE + "[axis=y]" if r < 0.05 else CR if r < 0.07 else BR if y > 4 or r < 0.3 else CUT
    t.shell(air, cave)
    nest(t, 11, 9, 1, 4)
    nest(t, 25, 18, 1, 4)
    for i, x in enumerate((15, 17, 19, 21)):
        rib(t, x, 10, 1, 4 - (i == 3), 5 - (i in (0, 3)), "z")
    for x in range(13, 24):
        t.put(x, 6, 10, BONE + "[axis=x]")
    for (x, z) in ((5, 20), (17, 22), (29, 9)):
        for y in range(1, 4 + t.rnd.randrange(3)):
            t.put(x, y, z, CR if y > 2 else CUT)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(6, 1, 23, "kind:combat")
    t.mobs([(8, 1, 18), (14, 1, 21), (5, 1, 14), (22, 1, 23), (29, 1, 17), (26, 1, 10), (18, 1, 6), (11, 1, 24), (18, 1, 17), (30, 1, 13)])
    return t


def sky_bridges():
    """Мосты созвездий: висячая площадка под куполом, к ней — четыре моста; внизу зеркальный зал."""
    t = Template("sky_bridges", 31, 24, 31, "combat")
    c = 15
    doors = [(c, 9, 0, "north"), (c, 9, 30, "south"), (30, 1, c, "east")]
    t.shell(cylinder(c, c, 14, 1, 13) | ellipsoid(c, 13, c, 14, 9, 14, 13) | entries(doors), paint(t, c, c, 0, 8, 8, 5))
    top = 8
    for (x, z) in disc(c, c, 5):
        d = math.hypot(x - c, z - c)
        t.set(x, top, z, AU if d > 4.6 else INL if d < 1 else TI)
        if d < 3.5:
            t.set(x, top - 1, z, TI)
        if d < 1.5:
            t.set(x, top - 2, z, CR)
    for k in range(6, 15):
        for s in (-1, 0, 1):
            for x, z in ((c + s, c - k), (c + s, c + k)):
                t.set(x, top, z, TI if s else SAND)
        for s in (-2, 2):
            for x, z in ((c + s, c - k), (c + s, c + k)):
                if (x, z) in t.interior:
                    t.set(x, top, z, AU)
                    if k % 4 == 3:
                        t.set(x, top + 1, z, ROD)
    # Два подъёма вдоль стены от пола к мостам: с запада к северному, с юго-востока к южному
    def h(a):
        out = []
        if 0.60 <= a <= 0.97:
            out.append(min(top, 1 + int((a - 0.60) / 0.33 * 8)))
        if 0.29 <= a <= 0.49:
            out.append(min(top, 1 + int((a - 0.29) / 0.17 * 8)))
        return out
    ramp(t, c, c, 12.3, 14, h, lambda x, y, z: SAND if (x + z) % 3 else CUT, under=TI)
    for (x, z) in ((8, 8), (22, 8), (8, 22), (22, 22)):
        column(t, x, z, 1, 6)
        t.set(x, 7, z, LA)
    for (x, z) in ((11, 11), (19, 11), (11, 19), (19, 19)):
        for y in range(top + 1, 21):
            t.put(x, y, z, CHAIN)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(c + 3, 1, 5, "kind:combat")
    t.mobs([(c, 9, 12), (c, 9, 18), (12, 9, c), (18, 9, c), (c, 1, 8), (c, 1, 22), (8, 1, c), (22, 1, c), (11, 1, 11), (19, 1, 19), (c, 9, 5), (c, 9, 25)])
    return t


def colonnade():
    """Неф драконьих стражей: цилиндрический свод, два ряда колонн, ниши со звёздами на постаментах."""
    t = Template("colonnade", 23, 15, 39, "combat")
    c = 11
    doors = [(c, 1, 0, "north"), (c, 1, 38, "south"), (22, 1, 19, "east")]
    air = set()
    for z in range(1, 38):
        for x in range(4, 19):
            for y in range(1, 14):
                if y <= 6 or ((x - c) / 7.5) ** 2 + ((y - 6) / 7.5) ** 2 <= 1:
                    air.add((x, y, z))
        if (z - 3) % 8 in (0, 1, 2) and not 17 <= z <= 21:
            for x in (2, 3, 19, 20):
                air |= {(x, y, z) for y in range(1, 5)}
    air |= entries(doors, 5)

    def nave(x, y, z, role):
        if role == "floor":
            if abs(x - c) <= 1:
                return AU if abs(x - c) == 1 and z % 2 else INL if x == c and z % 4 == 3 else TI
            return CUT if (x + z) % 4 == 0 else SAND
        if y >= 7:
            return AU if z % 8 == 0 else night(t)
        if y == 6:
            return AU
        return PI if z % 8 == 0 else CHS if y == 1 else BR if x <= 1 or x >= 21 else SAND
    t.shell(air, nave)
    for z in range(4, 37, 5):
        for x in (6, 16):
            column(t, x, z, 1, 7)
            for y in range(8, 13):
                t.put(x, y, z, PI)
    for z in range(3, 37, 8):
        for x in (2, 20):
            if (x, 1, z + 1) in air:
                t.put(x, 1, z + 1, PE)
                t.put(x, 2, z + 1, CR)
    for z in range(8, 36, 11):
        for y in range(9, 14):
            t.put(c, y, z, CHAIN)
        t.put(c, 8, z, CO)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(8, 1, 3, "kind:combat")
    t.mobs([(c, 1, 8), (9, 1, 13), (13, 1, 13), (c, 1, 19), (9, 1, 25), (13, 1, 25), (c, 1, 31), (4, 1, 15), (18, 1, 23), (4, 1, 30), (18, 1, 8), (8, 1, 35)])
    return t


def star_well():
    """Звёздный колодец: спираль по стене круглой шахты, посередине столб упавшей звезды."""
    t = Template("star_well", 21, 30, 21, "combat")
    c = 10
    doors = [(c, 1, 20, "south"), (0, 11, c, "west"), (20, 21, c, "east")]
    t.shell(cylinder(c, c, 9, 1, 24) | ellipsoid(c, 24, c, 9, 4, 9, 24) | entries(doors, 2), paint(t, c, c, 0, 12, 8, 4))

    # Подъём от юга по часовой: запад на 10, дальше круг до востока на 20
    def height(turn):  # turn — обороты от юга
        marks = ((0.0, 0), (0.06, 0), (0.20, 10), (0.30, 10), (0.70, 20), (0.80, 20))
        for (a0, h0), (a1, h1) in zip(marks, marks[1:]):
            if a0 <= turn <= a1:
                return h0 + (h1 - h0) * (turn - a0) / (a1 - a0)
        return None

    def h(a):
        turn = (a - 0.5) % 1
        v = height(turn)
        return [] if v is None or v < 1 else [int(v + 0.001)]
    ramp(t, c, c, 6.6, 9, h, lambda x, y, z: CUT if (x + z) % 3 == 0 else SAND, under=BR)
    for y in range(1, 27):
        for (x, z) in disc(c, c, 2 if y < 3 or y > 24 else 1):
            if y in (1, 2) or t.rnd.random() < 0.72:
                t.put(x, y, z, AU if y < 2 else CR if t.rnd.random() < 0.7 else LA)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(c + 3, 1, 16, "kind:combat")
    t.mobs([(c, 1, 6), (6, 1, c), (14, 1, c), (c, 1, 15), (6, 1, 6), (14, 1, 6), (13, 1, 13), (2, 11, c), (18, 21, c)])
    return t


def hoard():
    """Драконий клад: полукруглая пещера, посередине горы золота, на вершине кристаллы."""
    t = Template("hoard", 29, 14, 25, "combat")
    doors = [(14, 1, 24, "south"), (28, 1, 17, "east")]
    air = {p for p in ellipsoid(14, 1, 23, 13, 12, 21, 1) if p[2] <= 23 and p[1] <= 12} | entries(doors, 7)

    def cave(x, y, z, role):
        r = t.rnd.random()
        if role == "floor":
            return AU if r < 0.12 else RAW if r < 0.25 else CUT if r < 0.5 else SAND
        return night(t) if y > 5 else PI if (x * 3 + z) % 7 == 0 else CUT if y < 3 else BR
    t.shell(air, cave)
    for (cx, cz, r, hh) in ((8, 13, 4, 4), (18, 9, 5, 5), (20, 18, 2, 2)):
        for (x, z) in disc(cx, cz, r):
            top = round(hh * (1 - math.hypot(x - cx, z - cz) / (r + 0.8)) + t.rnd.uniform(-0.3, 0.3))
            for y in range(1, top + 1):
                t.put(x, y, z, AU if t.rnd.random() < 0.55 else RAW)
        t.put(cx, hh + 1, cz, CR)
        t.put(cx, hh + 2, cz, CR)
    rib(t, 12, 5, 1, 4, 6, "x")
    rib(t, 13, 19, 1, 3, 4, "x")
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(10, 1, 21, "kind:combat")
    t.mobs([(14, 1, 14), (13, 1, 9), (4, 1, 18), (24, 1, 13), (14, 1, 21), (8, 1, 19), (23, 1, 20), (11, 1, 7), (17, 1, 15)])
    return t


def astrolabe():
    """Астролябия: перекрёсток четырёх апсид, в середине вложенные золотые кольца на разных высотах."""
    t = Template("astrolabe", 25, 13, 25, "combat")
    c = 12
    doors = [(c, 1, 0, "north"), (c, 1, 24, "south"), (0, 1, c, "west"), (24, 1, c, "east")]
    air = cylinder(c, c, 6, 1, 5) | ellipsoid(c, 5, c, 6, 6, 6, 5)
    for dx, dz in ((0, -7), (0, 7), (-7, 0), (7, 0)):
        air |= cylinder(c + dx, c + dz, 4, 1, 4) | ellipsoid(c + dx, 4, c + dz, 4, 3, 4, 4)
    t.shell(air | entries(doors), paint(t, c, c, 0, 5, 8, 3))
    for k in range(-4, 5):
        y = 6 + round(math.sqrt(max(0, 16 - k * k)) * 0.8)
        t.put(c + k, y, c, AU)
        t.put(c, y, c + k, AU)
    for (x, z) in disc(c, c, 4) - disc(c, c, 3):
        t.put(x, 6, z, AU)
    t.put(c, 6, c, CO)
    t.put(c, 7, c, LA)
    t.fill(c, 1, c, c, 1, c, PE)
    t.set(c, 2, c, CR)
    for d in doors:
        t.door(*d, TH.corridors)
    t.marker(9, 1, 5, "kind:combat")
    t.mobs([(c, 1, 6), (c, 1, 18), (6, 1, c), (18, 1, c), (9, 1, 9), (15, 1, 15), (9, 1, 15), (15, 1, 9)])
    return t


def desert(t):
    """Пески под ночным небом: внизу песчаник пластами, выше — звёзды."""
    def f(x, y, z, role):
        r = t.rnd.random()
        if role == "floor":
            return CUT if r < 0.12 else "minecraft:sandstone" if r < 0.3 else SAND
        if y > 5:
            return night(t)
        return AU if y == 5 and r < 0.3 else BR if y >= 4 or r < 0.2 else CUT if (y + round(math.sin(x * 0.3) + math.sin(z * 0.3))) % 3 == 0 else SAND
    return f


def wild_small():
    t = Template("wild_small", 29, 14, 27, "combat")
    air = {p for p in ellipsoid(14, 1, 13, 13, 11, 12, 1) if p[1] < 13}
    return wild(t, air, [(14, 1, 26, "south"), (0, 1, 13, "west"), (28, 1, 13, "east")], desert(t), 10)


def wild_large():
    t = Template("wild_large", 41, 18, 37, "combat")
    air = ellipsoid(15, 1, 20, 14, 14, 15, 1) | ellipsoid(27, 1, 15, 13, 15, 14, 1)
    air = {p for p in air if 0 < p[0] < 40 and 0 < p[2] < 36 and p[1] < 17}
    return wild(t, air, [(27, 1, 0, "north"), (15, 1, 36, "south"), (0, 1, 20, "west"), (40, 1, 15, "east")], desert(t), 14)


def wild_long():
    t = Template("wild_long", 27, 15, 43, "combat")
    air = set()
    for z in range(2, 42):
        air |= {(x, y, zz) for x, y, zz in ellipsoid(round(13 + 3 * math.sin(z / 41 * math.tau)), 1, z, 9, 10 + round(2 * math.sin(z * 0.3)), 1, 1) if zz == z}
    air = {p for p in air if 0 < p[0] < 26 and p[1] < 14}
    return wild(t, air, [(13, 1, 0, "north"), (13, 1, 42, "south")], desert(t), 12)


def vault():
    t = Template("vault", 15, 11, 15, "vault")
    c = 7
    doors = [(c, 1, 14, "south")]
    t.shell(cylinder(c, c, 6, 1, 4) | ellipsoid(c, 4, c, 6, 5, 6, 4) | entries(doors), paint(t, c, c, 0, 5, 6, 3))
    for (x, z) in disc(c, 4, 2):
        t.put(x, 1, z, AU if (x + z) % 2 else RAW)
    t.air(c, 1, 4)
    t.set(c, 1, 4, PE)
    t.set(c, 2, 4, CR)
    for x in (3, 11):
        column(t, x, 9, 1, 5)
    t.marker(3, 1, 6, "chest")
    t.marker(11, 1, 6, "chest")
    t.door(*doors[0], TH.corridors)
    t.marker(5, 1, 11, "kind:vault")
    t.mobs([(5, 1, 8), (9, 1, 8), (c, 1, 9), (c, 1, 12)])
    return t


def boss_crater():
    """Кратер упавшей звезды: ярусы амфитеатра, рёбра купола, звезда в зените, гнездо Старейшины на севере."""
    t = Template("boss_crater", 43, 26, 43, "boss")
    c = 21
    doors = [(c, 4, 42, "south")]

    def level(x, z):
        d = math.hypot(x - c, z - c)
        if math.hypot(x - c, z - 6) <= 5:
            return 3  # помост гнезда
        if abs(x - c) <= 2 and 11 < z + 1 <= 13:
            return 14 - z - 1  # ступени к нему
        return 0 if d < 10.5 else 1 if d < 13.5 else 2 if d < 16.5 else 3
    air = {(x, y, z) for x, z in disc(c, c, 20) for y in range(level(x, z) + 1, 9)}
    air |= ellipsoid(c, 8, c, 20, 15, 20, 8) | entries(doors)

    def crater(x, y, z, role):
        d = math.hypot(x - c, z - c)
        a = math.atan2(z - c, x - c) / math.tau * 16
        ray = abs(a - round(a)) * math.tau * d / 16 < 0.6
        if y <= 3 and d < 20.6:
            edge = any(abs(d - e) < 0.7 for e in (11, 14, 17))
            if edge:
                return AU
            if d < 1.6:
                return LA
            if d < 10:
                return INL if ray and round(d) % 3 == 0 else TI if ray or round(d) == 6 else CR if t.rnd.random() < 0.04 else SAND
            return CUT if ray else SAND
        if ray and round(a) % 2 == 0:
            return AU if y > 9 else PI  # рёбра купола
        if y < 8:
            return CHS if y == 4 else CUT if y < 7 else BR
        return AU if y == 8 else night(t)
    t.shell(air, crater)
    # Падающая звезда в зените
    for (x, y, z) in ellipsoid(c, 19, c, 2, 2, 2):
        t.put(x, y, z, LA if (x + y + z) % 2 else CO)
    for k in range(3, 6):
        for dx, dy, dz in ((k, 0, 0), (-k, 0, 0), (0, 0, k), (0, 0, -k), (0, -k, 0)):
            t.put(c + dx, 19 + dy, c + dz, CR if k < 5 else ROD if dy == 0 else CR)
    # Гнездо на северном ярусе
    for (x, z) in disc(c, 6, 5):
        d = math.hypot(x - c, z - 6)
        if d > 4.3 and z < 9:
            t.put(x, 4, z, RAW)
            if z < 5:
                t.put(x, 5, z, AU if (x + z) % 2 else RAW)
    egg(t, c, 4, 3)
    egg(t, c - 2, 4, 4)
    egg(t, c + 2, 4, 4)
    for i in range(6):
        a = math.tau * (i + 0.5) / 6 + math.pi / 2
        x, z = round(c + math.cos(a) * 15), round(c + math.sin(a) * 15)
        base = level(x, z) + 1
        for y in range(base, base + 7):
            t.put(x, y, z, AU if y in (base, base + 6) else PI)
        t.put(x, base + 7, z, CR)
    rib(t, 9, 25, 3, 3, 6, "z")
    rib(t, 33, 25, 3, 3, 6, "z")
    t.door(*doors[0], TH.corridors)
    t.marker(c - 5, 4, 37, "kind:boss")
    t.marker(c, 1, 14, "boss")
    t.marker(c, 4, 38, "exit")
    for (x, z) in ((c - 3, 8), (c + 3, 8), (c - 2, 6), (c + 2, 6)):
        t.marker(x, 4, z, "chest")
    t.mobs([(13, 1, c), (29, 1, c), (15, 1, 27), (27, 1, 27), (15, 1, 15), (27, 1, 15), (c, 1, 29), (5, 4, 18), (37, 4, 18)])
    return t


# ===================== Переходы =====================

def tunnel(name, w, d, doors, axis_cells, windows=False, extra=None, h=8):
    """Звёздный тоннель: пять в ширину, полукруглый свод. axis_cells — клетки осевой линии."""
    t = Template(name, w, h, d, "passage")
    air = set()
    for (cx, cz) in axis_cells:
        for dx in (-2, -1, 0, 1, 2):
            for dz in (-2, -1, 0, 1, 2):
                top = 4 if max(abs(dx), abs(dz)) == 2 else 5 if max(abs(dx), abs(dz)) == 1 else 6
                air |= {(cx + dx, y, cz + dz) for y in range(1, top + 1)}
    air = {p for p in air if 0 < p[0] < w - 1 and 0 < p[2] < d - 1} | entries(doors, 2)
    axis = set(axis_cells)

    def f(x, y, z, role):
        if role == "floor":
            return AU if (x, z) in axis and (x + z) % 4 == 0 else TI if (x, z) in axis else SAND
        if y >= 4:
            return night(t)
        if windows and y in (2, 3) and (x + z) % 4 in (1, 2):
            return GLASS
        return PI if (x + z) % 5 == 0 else CUT if y > 1 else CHS
    t.shell(air, f)
    if extra:
        extra(t)
    for dd in doors:
        t.door(*dd, TH.rooms)
    m = sorted(axis)[len(axis) // 2]
    if t.get(m[0], 1, m[1]) is None:
        t.marker(m[0], 1, m[1], "kind:passage")
    return t


def corridor_straight():
    return tunnel("corridor_straight", 7, 11, [(3, 1, 0, "north"), (3, 1, 10, "south")], [(3, z) for z in range(1, 10)])


def corridor_long():
    return tunnel("corridor_long", 7, 21, [(3, 1, 0, "north"), (3, 1, 20, "south")], [(3, z) for z in range(1, 20)], windows=True)


def corridor_curve():
    """Дуга в четверть круга."""
    cells = {(round(12 - math.cos(k / 40 * math.pi / 2) * 9), round(12 - math.sin(k / 40 * math.pi / 2) * 9)) for k in range(41)}
    cells |= {(3, 12), (3, 11), (12, 3), (11, 3)}
    cells = {(x, z) for x, z in cells}
    return tunnel("corridor_curve", 14, 14, [(3, 1, 13, "south"), (13, 1, 3, "east")], cells)


def corridor_t():
    cells = [(x, 3) for x in range(1, 16)] + [(8, z) for z in range(3, 10)]
    return tunnel("corridor_t", 17, 11, [(8, 1, 10, "south"), (0, 1, 3, "west"), (16, 1, 3, "east")], cells)


def corridor_rotunda():
    """Ротонда на четыре стороны: колодец света посередине."""
    def core(t):
        t.set(8, 1, 8, PE)
        t.set(8, 2, 8, CR)
        t.set(8, 3, 8, ROD)
        t.marker(8, 1, 5, "kind:passage")
    cells = [(x, 8) for x in range(1, 16)] + [(8, z) for z in range(1, 16)] + [(x, z) for x, z in disc(8, 8, 3)]
    return tunnel("corridor_rotunda", 17, 17, [(8, 1, 0, "north"), (8, 1, 16, "south"), (0, 1, 8, "west"), (16, 1, 8, "east")], cells, extra=core)


def corridor_stairs():
    """Лестница под косым сводом."""
    t = Template("corridor_stairs", 7, 15, 17, "passage")
    doors = [(3, 1, 16, "south"), (3, 7, 0, "north")]

    def rise(z):
        return 0 if z >= 13 else 6 if z <= 6 else 13 - z - 0 if z > 6 else 6
    air = set()
    for z in range(1, 16):
        b = min(6, rise(z))
        for x in range(1, 6):
            top = b + (5 if abs(x - 3) == 2 else 6 if abs(x - 3) == 1 else 7)
            air |= {(x, y, z) for y in range(b + 1, top + 1)}

    def f(x, y, z, role):
        if role == "floor":
            b = min(6, rise(z))
            return stairs(SSTAIR, "north") if 7 <= z <= 12 and y == b else SAND if abs(x - 3) else TI
        return PI if z % 5 == 0 else night(t) if y > rise(z) + 3 else CUT
    t.shell(air | entries(doors, 2), f)
    for d in doors:
        t.door(*d, TH.rooms)
    t.marker(3, 7, 3, "kind:passage")
    return t


def corridor_bridge():
    """Мост созвездия над пустотой: дуга с золотыми перилами и парящими кристаллами."""
    t = Template("corridor_bridge", 9, 9, 21, "passage")
    t.open = True
    t.interior = {(x, z) for x in range(2, 7) for z in range(1, 20)}

    def b(z):
        return min(2, z - 1 if z < 10 else 19 - z) if 1 <= z <= 19 else 0
    for z in range(0, 21):
        y = max(0, min(2, (min(z, 20 - z) - 1) // 2))
        for x in range(2, 7):
            t.set(x, y, z, INL if x == 4 and z % 4 == 2 else TI if 2 < x < 6 else AU)
            if y and abs(x - 4) < 2:
                t.set(x, y - 1, z, BR)
        for x in (2, 6):
            t.set(x, y + 1, z, "moon_dark:star_bricks_wall" if z % 4 else PI)
            if z % 4 == 0 and 0 < z < 20:
                t.set(x, y + 2, z, LA)
        if y == 2:
            for x in (2, 6):
                t.set(x, 1, z, AU)
    for (x, y, z) in ((0, 4, 6), (8, 6, 10), (0, 5, 15), (8, 3, 4)):
        t.set(x, y, z, CR)
        t.set(x, y + 1, z, CR)
    for z in (0, 20):
        for x in range(1, 8):
            for y in range(0, 7):
                t.set(x, y, z, BR)
    t.door(4, 1, 0, "north", TH.rooms)
    t.door(4, 1, 20, "south", TH.rooms)
    t.marker(4, 3, 10, "kind:passage")
    return t


ROOMS = [(observatory, 3), (dragon_nest, 3), (sky_bridges, 2), (colonnade, 3), (star_well, 2), (hoard, 2), (astrolabe, 2), (vault, 2),
         (wild_small, 5), (wild_large, 5), (wild_long, 4)]
CORRIDORS = [(corridor_straight, 3), (corridor_long, 2), (corridor_curve, 3), (corridor_t, 2), (corridor_rotunda, 1), (corridor_stairs, 2), (corridor_bridge, 2)]


def main(root):
    return build(root, TH, start_hall, boss_crater, ROOMS, CORRIDORS)
