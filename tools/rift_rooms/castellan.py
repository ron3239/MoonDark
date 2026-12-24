"""
Комнаты разлома Кастелана: Цитадель-механизм. Всё по линейке — прямые углы, симметрия, цоколь, пилястры
через равный шаг и фриз; белый мрамор, золото, синие энергоканалы, шестерни и прессы.
"""
import math

from lib import CHAIN, Template as Base, Theme, build, pillar_state, slab as _slab, stairs, wild

# Палитра темы (геймкарта: «Кастелан (Цитадель) — белый мрамор, золото, синие светящиеся схемы»)
F = "moon_dark:citadel_tiles"
FT = "minecraft:smooth_quartz"
W = "moon_dark:citadel_bricks"
T = "moon_dark:citadel_panel"
P = pillar_state("moon_dark:citadel_pillar")
CH = "moon_dark:citadel_chiseled"
INL = "moon_dark:citadel_inlay"
G = "minecraft:light_blue_stained_glass"
L = "moon_dark:citadel_lamp"
M = AU = "minecraft:gold_block"
CU = "moon_dark:citadel_crystal"  # «синие схемы»
CUB = "moon_dark:citadel_core"
PE = "moon_dark:citadel_pedestal"
GR = "moon_dark:citadel_grate"
BF = "minecraft:blast_furnace[facing={f},lit=true]"
ANVIL = "minecraft:anvil[facing={f}]"
ROD = "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]"

TH = Theme("castellan", W, P, AU)
ROOMS_POOL, CORRIDORS_POOL = TH.rooms, TH.corridors


def stair(facing, half="bottom"):
    return stairs("moon_dark:citadel_bricks_stairs", facing, half)


def slab(kind="bottom"):
    return _slab("moon_dark:citadel_bricks_slab", kind)


class Template(Base):
    def __init__(self, name, w, h, d, kind):
        super().__init__(TH, name, w, h, d, kind)

    def cells(self, interior, y0, y1, wall=W, floor=F, ceil=FT):
        """Помещение с отделкой: цоколь из плит, пилястры через шесть блоков, фриз с каналом, кессоны потолка."""
        walls = super().cells(interior, y0, y1, wall, floor, ceil)
        for (x, z) in walls:
            along = x + z
            for y in range(y0 + 1, y1):
                if y == y0 + 1:
                    s = T
                elif y == y1 - 1:
                    s = CU if along % 6 in (2, 3, 4) else CH
                elif along % 6 == 0:
                    s = P
                elif y == y0 + 5 and y1 - y0 > 8:
                    s = AU if along % 6 in (1, 5) else INL
                elif y > y0 + 7 and (y - y0) % 7 == 0:
                    s = AU
                else:
                    continue
                self.set(x, y, z, s)
        if ceil:
            for (x, z) in self.interior:
                if x % 5 == 0 or z % 5 == 0:
                    self.set(x, y1, z, T)
        return walls

    def box(self, x0, z0, x1, z1, y0, y1, **kw):
        return self.cells([(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)], y0, y1, **kw)


def lantern_ceiling(t, y, step=5, offset=2):
    for (x, z) in t.interior:
        if (x - offset) % step == 0 and (z - offset) % step == 0 and t.get(x, y, z) is not None:
            t.set(x, y, z, L)


def floor_grid(t, step=6, offset=0):
    for (x, z) in t.interior:
        a, b = (x - offset) % step == 0, (z - offset) % step == 0
        if t.get(x, 0, z) == F and (a or b):
            t.set(x, 0, z, INL if a and b else FT)


def pillar(t, x, z, y0, y1, w=1, mat=P, band=None):
    """Колонна с золотой базой и капителью."""
    for xx in range(x - w + 1, x + w):
        for zz in range(z - w + 1, z + w):
            for y in range(y0, y1 + 1):
                t.set(xx, y, zz, band if band and y in band[0] else AU if mat == P and y in (y0, y1) else mat)


# ===================== Комнаты =====================

def start_hall():
    t = Template("start_hall", 15, 9, 15, "start")
    t.box(1, 1, 13, 13, 0, 8)
    floor_grid(t, 4, 3)
    for (x, z) in ((7, 7),):
        t.set(x, 0, z, L)
    for (x, z) in ((2, 2), (12, 2), (2, 12), (12, 12)):
        pillar(t, x, z, 1, 7, mat=P)
        t.set(x, 4, z, L)
    lantern_ceiling(t, 8, 4, 3)
    t.anchor(7, 1, 7)
    t.door(7, 1, 0, "north", CORRIDORS_POOL)
    t.marker(7, 1, 12, "exit")
    t.marker(4, 1, 10, "kind:start")
    return t


def hall_great():
    t = Template("hall_great", 29, 15, 29, "combat")
    t.box(1, 1, 27, 27, 0, 14)
    floor_grid(t, 7, 0)
    # Галерея по периметру на высоте 7 с бортиком
    for (x, z) in t.interior:
        if x <= 2 or x >= 26 or z <= 2 or z >= 26:
            t.set(x, 7, z, F)
    for (x, z) in t.interior:
        if t.get(x, 7, z) == F and any((x + dx, z + dz) in t.interior and t.get(x + dx, 7, z + dz) is None
                                       for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))):
            t.set(x, 8, z, slab())
    # Лестницы на галерею: вдоль западной стены на север, вдоль восточной на юг
    for k in range(1, 8):
        z = 25 - k
        for x in (1, 2):
            t.fill(x, 1, z, x, k - 1, z, W) if k > 1 else None
            t.set(x, k, z, stair("north"))
            t.air(x, 7, z) if k < 7 else None
            t.air(x, 8, z)
        z2 = 3 + k
        for x in (26, 27):
            t.fill(x, 1, z2, x, k - 1, z2, W) if k > 1 else None
            t.set(x, k, z2, stair("south"))
            t.air(x, 7, z2) if k < 7 else None
            t.air(x, 8, z2)
    # Четыре мощные колонны с поясом света и центральный помост-ядро
    for (x, z) in ((8, 8), (20, 8), (8, 20), (20, 20)):
        pillar(t, x, z, 1, 13, w=2, mat=P)
        for xx in range(x - 1, x + 2):
            for zz in range(z - 1, z + 2):
                t.set(xx, 6, zz, G)
                t.set(xx, 1, zz, T)
    for x in range(11, 18):
        for z in range(11, 18):
            t.set(x, 1, z, FT if (x in (11, 17) or z in (11, 17)) else T)
    for x in range(13, 16):
        for z in range(13, 16):
            t.set(x, 2, z, M)
    t.set(14, 3, 14, G)
    t.set(14, 4, 14, G)
    t.set(14, 5, 14, L)
    for y in range(6, 14):
        t.set(14, y, 14, CHAIN)
    for (x, z) in ((13, 13), (15, 13), (13, 15), (15, 15)):
        t.set(x, 3, z, ROD)
    lantern_ceiling(t, 14, 6, 2)
    t.door(14, 1, 0, "north", CORRIDORS_POOL)
    t.door(14, 1, 28, "south", CORRIDORS_POOL)
    t.door(0, 1, 14, "west", CORRIDORS_POOL)
    t.door(28, 1, 14, "east", CORRIDORS_POOL)
    t.marker(5, 1, 5, "kind:combat")
    t.mobs([(5, 1, 14), (23, 1, 14), (14, 1, 5), (14, 1, 23), (11, 1, 8), (17, 1, 20), (5, 1, 22), (23, 1, 6),
            (1, 8, 14), (27, 8, 20), (14, 8, 1), (14, 8, 27)])
    return t


def arena_pit():
    t = Template("arena_pit", 31, 13, 31, "combat")
    c = 15
    inside = [(x, z) for x in range(1, 30) for z in range(1, 30)
              if abs(x - c) <= 14 and abs(z - c) <= 14 and abs(x - c) + abs(z - c) <= 21]
    t.cells(inside, 0, 12)
    # Пол-обод на y = 3, яма радиусом 7 на y = 0
    for (x, z) in t.interior:
        r = ((x - c) ** 2 + (z - c) ** 2) ** 0.5
        if r > 7.5:
            for y in range(1, 4):
                t.set(x, y, z, CU if (y == 3 and 7.5 < r <= 8.5) else (F if y == 3 else W))
        else:
            t.set(x, 0, z, FT if (x + z) % 4 == 0 else F)
    # Спуски в яму с севера и юга
    for x in (14, 15, 16):
        for i, (z, y) in enumerate(((7, 2), (8, 1), (9, 0))):
            t.set(x, y, z, stair("north"))
            for yy in range(y + 1, 4):
                t.air(x, yy, z)
        for i, (z, y) in enumerate(((23, 2), (22, 1), (21, 0))):
            t.set(x, y, z, stair("south"))
            for yy in range(y + 1, 4):
                t.air(x, yy, z)
    # Механическое ядро в центре ямы и цепи к потолку
    for x in range(14, 17):
        for z in range(14, 17):
            t.set(x, 1, z, M)
    t.set(15, 2, 15, G)
    t.set(15, 3, 15, L)
    for y in range(4, 12):
        t.set(15, y, 15, CHAIN)
    # Столбы по обводу ямы
    for (x, z) in ((6, 6), (24, 6), (6, 24), (24, 24), (15, 4), (15, 26), (4, 15), (26, 15)):
        if (x, z) in t.interior:
            pillar(t, x, z, 4, 11, mat=P)
            t.set(x, 8, z, L)
    lantern_ceiling(t, 12, 6, 3)
    t.door(15, 4, 0, "north", CORRIDORS_POOL)
    t.door(15, 4, 30, "south", CORRIDORS_POOL)
    t.door(0, 4, 15, "west", CORRIDORS_POOL)
    t.marker(9, 4, 9, "kind:combat")
    t.mobs([(12, 1, 12), (18, 1, 12), (12, 1, 18), (18, 1, 18), (11, 1, 15), (19, 1, 15),
            (8, 4, 20), (22, 4, 9), (22, 4, 21), (9, 4, 22), (3, 4, 12), (27, 4, 18)])
    return t


def gallery():
    t = Template("gallery", 23, 16, 33, "combat")
    t.box(1, 1, 21, 31, 0, 15)
    floor_grid(t, 6, 1)
    # Верхние галереи вдоль длинных стен (y = 7), подпорки
    for (x, z) in t.interior:
        if x <= 4 or x >= 18:
            t.set(x, 7, z, F)
    for z in range(1, 32):
        t.set(4, 8, z, slab())
        t.set(18, 8, z, slab())
    for z in range(4, 31, 6):
        for x in (4, 18):
            pillar(t, x, z, 1, 6, mat=P)
            t.set(x, 4, z, L)
    # Лестницы: западная вверх на север, восточная вверх на юг; проём в полу галереи
    for k in range(1, 8):
        z = 18 - k
        for x in (1, 2):
            if k > 1:
                t.fill(x, 1, z, x, k - 1, z, W)
            t.set(x, k, z, stair("north"))
            if k < 7:
                t.air(x, 7, z)
            t.air(x, 8, z)
        z2 = 14 + k
        for x in (20, 21):
            if k > 1:
                t.fill(x, 1, z2, x, k - 1, z2, W)
            t.set(x, k, z2, stair("south"))
            if k < 7:
                t.air(x, 7, z2)
            t.air(x, 8, z2)
    # Цех посередине: печи и наковальни рядами, станина с цепями
    for z in range(6, 28, 5):
        t.set(9, 1, z, BF.format(f="east"))
        t.set(13, 1, z, BF.format(f="west"))
        t.set(11, 1, z, M)
        t.set(11, 2, z, ANVIL.format(f="north"))
        for y in range(3, 15):
            t.set(11, y, z, CHAIN)
    # Окна света высоко в стенах
    for z in range(3, 31, 4):
        for y in (10, 11, 12):
            t.set(0, y, z, G)
            t.set(22, y, z, G)
    lantern_ceiling(t, 15, 5, 1)
    t.door(11, 1, 32, "south", CORRIDORS_POOL)
    t.door(2, 8, 0, "north", CORRIDORS_POOL)
    t.door(22, 1, 10, "east", CORRIDORS_POOL)
    t.marker(7, 1, 3, "kind:combat")
    t.mobs([(7, 1, 8), (15, 1, 12), (7, 1, 20), (15, 1, 24), (11, 1, 29), (7, 1, 28), (15, 1, 4),
            (2, 8, 25), (20, 8, 5), (2, 8, 5), (20, 8, 27)])
    return t


def tower_shaft():
    t = Template("tower_shaft", 15, 26, 15, "combat")
    t.box(1, 1, 13, 13, 0, 25)
    floor_grid(t, 4, 3)
    # Пролёт 1: вдоль западной стены на север, y 1..10
    for i in range(10):
        z, y = 12 - i, 1 + i
        for x in (1, 2):
            if y > 1:
                t.fill(x, 1, z, x, y - 1, z, W)
            t.set(x, y, z, stair("north"))
    for x in (1, 2):
        for z in (1, 2):
            t.fill(x, 1, z, x, 10, z, W)
    # Пролёт 2: вдоль северной стены на восток, y 11..19, площадка y 20
    for i in range(9):
        x, y = 3 + i, 11 + i
        for z in (1, 2):
            t.set(x, y, z, stair("east"))
            t.fill(x, y - 3, z, x, y - 1, z, W)
    for x in (12, 13):
        for z in (1, 2, 3):
            t.fill(x, 17, z, x, 20, z, W)
    # Ярусы света и люстра в шахте
    for y in (6, 12, 18, 23):
        for (x, z) in ((0, 7), (14, 7), (7, 0), (7, 14)):
            t.set(x, y, z, G)
    for y in range(14, 25):
        t.set(7, y, 7, CHAIN)
    t.set(7, 13, 7, L)
    for (x, z) in ((5, 5), (9, 5), (5, 9), (9, 9)):
        pillar(t, x, z, 1, 3, mat=M)
        t.set(x, 4, z, CUB)
    lantern_ceiling(t, 25, 4, 3)
    t.door(7, 1, 14, "south", CORRIDORS_POOL)
    t.door(0, 11, 2, "west", CORRIDORS_POOL)
    t.door(14, 21, 2, "east", CORRIDORS_POOL)
    t.marker(11, 1, 11, "kind:combat")
    t.mobs([(7, 1, 4), (11, 1, 9), (4, 1, 11), (10, 1, 12), (7, 1, 10), (1, 11, 1), (13, 21, 3), (12, 21, 1)])
    return t


def forge_l():
    t = Template("forge_l", 25, 12, 25, "combat")
    inside = [(x, z) for x in range(1, 11) for z in range(1, 24)] + [(x, z) for x in range(1, 24) for z in range(14, 24)]
    t.cells(inside, 0, 11)
    floor_grid(t, 5, 3)
    # Печи вдоль стен, наковальни, прессы на цепях
    for z in range(3, 22, 3):
        t.set(1, 1, z, BF.format(f="east"))
    for x in range(13, 23, 3):
        t.set(x, 1, 23, BF.format(f="north"))
    for (x, z) in ((6, 5), (6, 10), (14, 18), (19, 18)):
        for xx in (x - 1, x, x + 1):
            t.set(xx, 1, z, M)
        t.set(x, 2, z, ANVIL.format(f="east"))
        t.set(x, 7, z, M)
        t.set(x, 6, z, M)
        for y in range(8, 11):
            t.set(x, y, z, CHAIN)
    for (x, z) in ((10, 14), (5, 18)):
        pillar(t, x, z, 1, 10, w=1, mat=P)
        t.set(x, 5, z, L)
    for (x, z) in t.interior:
        if (x == 10 and z < 14) or (z == 14 and x > 10):
            t.set(x, 10, z, CU)
    lantern_ceiling(t, 11, 5, 3)
    t.door(5, 1, 0, "north", CORRIDORS_POOL)
    t.door(24, 1, 18, "east", CORRIDORS_POOL)
    t.marker(3, 1, 1, "kind:combat")
    t.mobs([(5, 1, 3), (8, 1, 8), (3, 1, 13), (8, 1, 16), (12, 1, 20), (17, 1, 16), (21, 1, 20), (3, 1, 21), (22, 1, 15)])
    return t


def crossroads():
    t = Template("crossroads", 19, 12, 19, "combat")
    t.box(1, 1, 17, 17, 0, 11)
    floor_grid(t, 3, 0)
    for x in range(8, 11):
        for z in range(8, 11):
            t.set(x, 1, z, CU)
    for y in range(2, 10):
        t.set(9, y, 9, G if y % 3 else L)
    t.set(9, 10, 9, M)
    for (x, z) in ((4, 4), (14, 4), (4, 14), (14, 14)):
        pillar(t, x, z, 1, 10, mat=P)
        t.set(x, 5, z, L)
    lantern_ceiling(t, 11, 4, 3)
    t.door(9, 1, 0, "north", CORRIDORS_POOL)
    t.door(9, 1, 18, "south", CORRIDORS_POOL)
    t.door(0, 1, 9, "west", CORRIDORS_POOL)
    t.door(18, 1, 9, "east", CORRIDORS_POOL)
    t.marker(2, 1, 2, "kind:combat")
    t.mobs([(6, 1, 6), (12, 1, 12), (6, 1, 12), (12, 1, 6), (9, 1, 3), (9, 1, 15)])
    return t


def gear(t, cx, y, cz, r, mat, hub=CUB, phase=0.0):
    """Шестерня плашмя: обод, спицы, зубья."""
    for x in range(cx - r - 1, cx + r + 2):
        for z in range(cz - r - 1, cz + r + 2):
            d = math.hypot(x - cx, z - cz)
            a = (math.atan2(z - cz, x - cx) / math.tau + phase) * (r * 2)
            tooth = r + 0.5 < d <= r + 1.5 and abs(a - round(a)) < 0.27
            spoke = d < r and (abs(x - cx) < 1 or abs(z - cz) < 1)
            if (r - 1.2 < d <= r + 0.5 or tooth or spoke or d < 1.5) and (x, z) in t.interior:
                t.set(x, y, z, hub if d < 0.5 else mat)


def gear_hall():
    """Часовой зал: пол — механизм из сцепленных шестерён, над ним такие же на цепях, между ними маятник."""
    t = Template("gear_hall", 27, 17, 27, "combat")
    c = 13
    inside = [(x, z) for x in range(1, 26) for z in range(1, 26) if abs(x - c) + abs(z - c) <= 17]
    t.cells(inside, 0, 16)
    gear(t, c, 0, c, 6, AU)
    for (x, z, ph) in ((5, 5, 0.1), (21, 5, 0.0), (5, 21, 0.0), (21, 21, 0.1)):
        gear(t, x, 0, z, 4, CU if (x == z) else AU, L, ph)
    gear(t, 9, 9, 9, 4, AU)
    gear(t, 18, 11, 17, 5, T)
    gear(t, 17, 8, 8, 2, AU, L)
    for (x, y, z) in ((9, 9, 9), (18, 11, 17), (17, 8, 8)):
        for yy in range(y + 1, 16):
            t.set(x, yy, z, CHAIN)
    for y in range(5, 16):
        t.set(c, y, c, CHAIN)
    for (dx, dy, dz) in ((0, 0, 0), (1, 0, 0), (-1, 0, 0), (0, 0, 1), (0, 0, -1), (0, 1, 0), (0, -1, 0)):
        t.set(c + dx, 5 + dy, c + dz, CUB if dx or dz else AU)
    for (x, z) in ((7, 13), (19, 13), (13, 7), (13, 19)):
        pillar(t, x, z, 1, 15, mat=P)
        t.set(x, 5, z, L)
    lantern_ceiling(t, 16, 6, 1)
    t.door(c, 1, 0, "north", CORRIDORS_POOL)
    t.door(c, 1, 26, "south", CORRIDORS_POOL)
    t.door(26, 1, c, "east", CORRIDORS_POOL)
    t.marker(9, 1, 3, "kind:combat")
    t.mobs([(10, 1, 10), (16, 1, 16), (10, 1, 16), (16, 1, 10), (4, 1, 13), (22, 1, 13), (13, 1, 4), (13, 1, 22), (7, 1, 19), (19, 1, 7), (20, 1, 20)])
    return t


def garden(name, w, h, d, cells, doors, points):
    """Зимний сад Цитадели: та же отделка по линейке, а растёт и стоит в нём каждый раз разное (rift/RiftDecor)."""
    t = Template(name, w, h, d, "combat")
    t.cells(cells, 0, h - 1)
    lantern_ceiling(t, h - 1)
    return wild(t, None, doors, None, points)


def wild_small():
    cells = [(x, z) for x in range(1, 28) for z in range(1, 26) if not (min(x, 28 - x) < 4 and min(z, 26 - z) < 4)]
    return garden("wild_small", 29, 13, 27, cells, [(14, 1, 26, "south"), (0, 1, 13, "west"), (28, 1, 13, "east")], 10)


def wild_large():
    cells = [(x, z) for x in range(1, 40) for z in range(1, 36) if 8 < x < 32 or 7 < z < 29]
    return garden("wild_large", 41, 16, 37, cells, [(20, 1, 0, "north"), (20, 1, 36, "south"), (0, 1, 18, "west"), (40, 1, 18, "east")], 14)


def wild_long():
    cells = [(x, z) for x in range(1, 26) for z in range(1, 42) if 4 < x < 22 or z % 14 > 5]
    return garden("wild_long", 27, 14, 43, cells, [(13, 1, 0, "north"), (13, 1, 42, "south")], 12)


def vault():
    t = Template("vault", 13, 9, 13, "vault")
    t.box(1, 1, 11, 11, 0, 8, wall=W)
    for (x, z) in t.interior:
        t.set(x, 0, z, FT if (x + z) % 2 else F)
    for x in range(1, 12):
        for y in (2, 5):
            t.set(x, y, 0, CU)
    for (x, z) in ((2, 2), (10, 2)):
        pillar(t, x, z, 1, 7, mat=M)
        t.set(x, 4, z, L)
    t.set(6, 1, 1, M)
    t.set(6, 2, 1, CUB)
    lantern_ceiling(t, 8, 4, 2)
    t.door(6, 1, 12, "south", CORRIDORS_POOL)
    t.marker(3, 1, 9, "kind:vault")
    t.marker(4, 1, 2, "chest")
    t.marker(8, 1, 2, "chest")
    t.mobs([(4, 1, 6), (8, 1, 6), (6, 1, 4), (6, 1, 9)])
    return t


def boss_citadel():
    t = Template("boss_citadel", 39, 22, 39, "boss")
    t.box(1, 1, 37, 37, 0, 21)
    for (x, z) in t.interior:
        r = ((x - 19) ** 2 + (z - 21) ** 2) ** 0.5
        if 9.5 < r <= 10.5:
            t.set(x, 0, z, CU)
        elif r <= 3.5:
            t.set(x, 0, z, L if r <= 1 else FT)
    # Помост на севере: ступени и трон-механизм
    for x in range(10, 29):
        for z in range(2, 9):
            t.fill(x, 1, z, x, 3, z, T)
    for x in range(12, 27):
        t.set(x, 3, 9, stair("north"))
        t.set(x, 2, 10, stair("north"))
        t.set(x, 1, 11, stair("north"))
        t.fill(x, 1, 9, x, 2, 9, T)
        t.set(x, 1, 10, T)
    for x in range(16, 23):
        for y in range(4, 11):
            t.set(x, y, 2, M if x in (16, 22) or y in (4, 10) else G)
    t.set(19, 7, 2, L)
    # Кольцо колонн
    for i in range(8):
        a = math.pi * 2 * i / 8
        x, z = round(19 + math.cos(a) * 13), round(21 + math.sin(a) * 13)
        if (x, z) in t.interior and z > 10 and not (x == 19 and z > 30):  # не загораживать вход
            pillar(t, x, z, 1, 20, w=2, mat=P)
            for xx in (x - 1, x, x + 1):
                for zz in (z - 1, z, z + 1):
                    t.set(xx, 8, zz, G)
                    t.set(xx, 14, zz, L if (xx, zz) == (x, z) else T)
    # Люстры
    for (x, z) in ((19, 21), (11, 28), (27, 28), (11, 14), (27, 14)):
        for y in range(15, 21):
            t.set(x, y, z, CHAIN)
        t.set(x, 14, z, L)
    lantern_ceiling(t, 21, 6, 1)
    t.door(19, 1, 38, "south", CORRIDORS_POOL)
    t.marker(4, 1, 34, "kind:boss")
    t.marker(19, 4, 6, "boss")
    t.marker(19, 1, 33, "exit")
    for (x, z) in ((12, 5), (26, 5), (13, 7), (25, 7)):
        t.marker(x, 4, z, "chest")
    t.mobs([(10, 1, 20), (28, 1, 20), (14, 1, 30), (24, 1, 30), (19, 1, 15), (19, 1, 27)])
    return t


# ===================== Коридоры =====================

def corridor(name, cells, w, h, d, doors, light_every=4, extra=None):
    t = Template(name, w, h, d, "passage")
    t.cells(cells, 0, h - 1)
    for (x, z) in t.interior:
        if t.get(x, 0, z) == F and (x + z) % 2 == 0:
            t.set(x, 0, z, FT)
    lantern_ceiling(t, h - 1, light_every, 2)
    for (x, y, z, f) in doors:
        t.door(x, y, z, f, ROOMS_POOL)
    if extra:
        extra(t)
    first = sorted(t.interior)[len(t.interior) // 2]
    t.marker(first[0], 1, first[1], "kind:passage")
    return t


def corridor_straight():
    return corridor("corridor_straight", [(x, z) for x in range(1, 4) for z in range(1, 10)], 5, 6, 11,
                    [(2, 1, 0, "north"), (2, 1, 10, "south")])


def corridor_long():
    def windows(t):
        for z in range(3, 17, 4):
            for y in (2, 3):
                t.set(0, y, z, G)
                t.set(4, y, z, G)
    return corridor("corridor_long", [(x, z) for x in range(1, 4) for z in range(1, 18)], 5, 6, 19,
                    [(2, 1, 0, "north"), (2, 1, 18, "south")], extra=windows)


def corridor_l():
    cells = [(x, z) for x in range(1, 4) for z in range(1, 8)] + [(x, z) for x in range(1, 8) for z in range(1, 4)]
    return corridor("corridor_l", cells, 9, 6, 9, [(2, 1, 8, "south"), (8, 1, 2, "east")])


def corridor_t():
    cells = [(x, z) for x in range(1, 12) for z in range(1, 4)] + [(x, z) for x in range(5, 8) for z in range(1, 8)]
    return corridor("corridor_t", cells, 13, 6, 9, [(6, 1, 8, "south"), (0, 1, 2, "west"), (12, 1, 2, "east")])


def corridor_cross():
    cells = [(x, z) for x in range(5, 8) for z in range(1, 12)] + [(x, z) for x in range(1, 12) for z in range(5, 8)]

    def core(t):
        t.set(6, 5, 6, L)
    return corridor("corridor_cross", cells, 13, 6, 13,
                    [(6, 1, 0, "north"), (6, 1, 12, "south"), (0, 1, 6, "west"), (12, 1, 6, "east")], extra=core)


def corridor_stairs():
    t = Template("corridor_stairs", 5, 12, 15, "passage")
    t.box(1, 1, 3, 13, 0, 11)
    for k in range(1, 7):
        z = 13 - k
        for x in (1, 2, 3):
            t.fill(x, 1, z, x, k - 1, z, W) if k > 1 else None
            t.set(x, k, z, stair("north"))
    for z in range(1, 7):
        for x in (1, 2, 3):
            t.fill(x, 1, z, x, 6, z, T)
    for z in (4, 10):
        t.set(2, 11, z, L)
    for z in (3, 8, 12):
        t.set(0, 6, z, G)
        t.set(4, 6, z, G)
    t.door(2, 1, 14, "south", ROOMS_POOL)
    t.door(2, 7, 0, "north", ROOMS_POOL)
    t.marker(2, 7, 3, "kind:passage")
    return t


def corridor_bridge():
    t = Template("corridor_bridge", 7, 8, 17, "passage")
    t.open = True
    # Открытый мост над пустотой между двумя арками
    for z in range(0, 17):
        for x in range(1, 6):
            t.set(x, 0, z, FT if x in (1, 5) else F)
        t.set(1, 1, z, slab())
        t.set(5, 1, z, slab())
    for z in (0, 16):
        for x in range(0, 7):
            for y in range(0, 7):
                t.set(x, y, z, W)
    for x in range(2, 5):
        for z in range(1, 16):
            t.air(x, 1, z)
    for z in (5, 11):
        for x in (1, 5):
            pillar(t, x, z, 1, 6, mat=P)
            t.set(x, 7, z, L)
        for x in range(1, 6):
            t.set(x, 6, z, T)
    t.interior = {(x, z) for x in range(2, 5) for z in range(1, 16)}
    t.door(3, 1, 0, "north", ROOMS_POOL)
    t.door(3, 1, 16, "south", ROOMS_POOL)
    t.marker(3, 1, 8, "kind:passage")
    return t


# Зал босса — не в пуле комнат: код пристыковывает его к самому дальнему свободному проходу коридора
ROOMS = [(hall_great, 3), (arena_pit, 2), (gallery, 3), (tower_shaft, 2), (forge_l, 3), (crossroads, 2), (gear_hall, 3), (vault, 2),
         (wild_small, 5), (wild_large, 5), (wild_long, 4)]
CORRIDORS = [(corridor_straight, 4), (corridor_long, 2), (corridor_l, 3), (corridor_t, 2), (corridor_cross, 1),
             (corridor_stairs, 2), (corridor_bridge, 2)]


def main(root):
    return build(root, TH, start_hall, boss_citadel, ROOMS, CORRIDORS)
