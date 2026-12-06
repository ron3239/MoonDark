"""
Комнаты разлома Кастелана (этап 4.2, правки 7): отдельные шаблоны структур, которые собирает
ванильная Jigsaw-генерация. Запуск: python tools/rift_rooms/castellan.py <корень ресурсов>.

Соглашения (их же читает код мода, rift/RiftJigsaw):
- пол шаблона на y = 0, ноги на y = 1; стены цельные, проходы не вырезаны;
- проход — jigsaw-блок в плоскости стены на уровне ног, лицом наружу, имя и цель «moon_dark:door»;
  если к нему ничего не пристыковалось, он становится стеной (final_state), дыр в пустоту нет;
  состыкованные проходы 3 × 4 код прорезает сам после сборки;
- двери комнат ведут в пул коридоров, двери коридоров — в пул комнат: зал — коридор — зал;
- зал босса (пул boss) код ставит отдельно: к свободному проходу коридора, самому дальнему от начала;
- метки — структурные блоки DATA: «kind:<вид>», «mob», «boss», «chest», «exit».
"""
import json
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
import nbt  # noqa: E402

NS = "moon_dark"
THEME = "castellan"
DATA_VERSION = 3955  # 1.21.1

# Палитра темы (геймкарта: «Кастелан (Цитадель) — белый мрамор, золото, синие светящиеся схемы»)
F = "minecraft:calcite"
FT = "minecraft:smooth_quartz"
W = "minecraft:quartz_bricks"
WC = "minecraft:polished_diorite"
T = "minecraft:smooth_quartz"
P = "minecraft:chiseled_quartz_block"
G = "minecraft:light_blue_stained_glass"
L = "minecraft:sea_lantern"
M = "minecraft:gold_block"
AU = "minecraft:gold_block"
CU = "minecraft:light_blue_concrete"  # «синие схемы»
CUB = "minecraft:sea_lantern"
CHAIN = "minecraft:chain[axis=y,waterlogged=false]"
BF = "minecraft:blast_furnace[facing={f},lit=true]"
ANVIL = "minecraft:anvil[facing={f}]"
ROD = "minecraft:lightning_rod[facing=up,powered=false,waterlogged=false]"


def stair(facing, half="bottom"):
    return f"minecraft:quartz_stairs[facing={facing},half={half},shape=straight,waterlogged=false]"


def slab(kind="bottom"):
    return f"minecraft:smooth_quartz_slab[type={kind},waterlogged=false]"


ROOMS_POOL = f"{NS}:rift/{THEME}/rooms"
CORRIDORS_POOL = f"{NS}:rift/{THEME}/corridors"
DIRS = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}


class Template:
    def __init__(self, name, w, h, d, kind):
        self.name, self.w, self.h, self.d, self.kind = name, w, h, d, kind
        self.blocks = {}
        self.doors = []

    # ----- блоки -----
    def set(self, x, y, z, state, tag=None):
        assert 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d, (self.name, x, y, z)
        self.blocks[(x, y, z)] = (state, tag)

    def air(self, x, y, z):
        self.blocks.pop((x, y, z), None)

    def get(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return b[0] if b else None

    def fill(self, x0, y0, z0, x1, y1, z1, state):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    if state is None:
                        self.air(x, y, z)
                    else:
                        self.set(x, y, z, state)

    def cells(self, interior, y0, y1, wall=W, floor=F, ceil=FT):
        """Помещение по клеткам: пол на y0 под клетками и стенами, стены до y1, потолок y1 над клетками."""
        interior = set(interior)
        walls = set()
        for (x, z) in interior:
            for dx in (-1, 0, 1):
                for dz in (-1, 0, 1):
                    c = (x + dx, z + dz)
                    if c not in interior:
                        walls.add(c)
        for (x, z) in interior:
            self.set(x, y0, z, floor)
            for y in range(y0 + 1, y1):
                self.air(x, y, z)
            if ceil:
                self.set(x, y1, z, ceil)
        for (x, z) in walls:
            for y in range(y0, y1 + 1):
                self.set(x, y, z, wall)
        self.interior = interior
        return walls

    def box(self, x0, z0, x1, z1, y0, y1, **kw):
        return self.cells([(x, z) for x in range(x0, x1 + 1) for z in range(z0, z1 + 1)], y0, y1, **kw)

    # ----- проходы и метки -----
    def door(self, x, y, z, facing, pool):
        dx, dz = DIRS[facing]
        lat = (1, 0) if dx == 0 else (0, 1)
        # Рама прохода в плоскости стены: столбы по бокам и перемычка
        for s in (-2, 2):
            for yy in range(y, y + 4):
                self.set(x + lat[0] * s, yy, z + lat[1] * s, P)
        for s in range(-2, 3):
            self.set(x + lat[0] * s, y + 4, z + lat[1] * s, AU)  # золотая перемычка
        for s in (-1, 0, 1):
            for yy in range(y, y + 4):
                self.set(x + lat[0] * s, yy, z + lat[1] * s, W)
        tag = {"id": "minecraft:jigsaw", "name": f"{NS}:door", "target": f"{NS}:door", "pool": pool,
               "joint": "aligned", "final_state": W, "placement_priority": 0, "selection_priority": 0}
        self.set(x, y, z, f"minecraft:jigsaw[orientation={facing}_up]", tag)
        self.doors.append((x, y, z, facing))

    def anchor(self, x, y, z):
        tag = {"id": "minecraft:jigsaw", "name": f"{NS}:start", "target": "minecraft:empty", "pool": "minecraft:empty",
               "joint": "rollable", "final_state": "minecraft:air", "placement_priority": 0, "selection_priority": 0}
        self.set(x, y, z, "minecraft:jigsaw[orientation=up_north]", tag)

    def marker(self, x, y, z, meta):
        assert self.get(x, y, z) is None, (self.name, "метка в блоке", x, y, z, meta, self.get(x, y, z))
        self.set(x, y, z, "minecraft:structure_block[mode=data]",
                 {"id": "minecraft:structure_block", "mode": "DATA", "metadata": meta, "name": "",
                  "posX": 0, "posY": 1, "posZ": 0, "sizeX": 0, "sizeY": 0, "sizeZ": 0, "rotation": "NONE",
                  "mirror": "NONE", "author": "moon_dark", "ignoreEntities": nbt.Byte(1), "powered": nbt.Byte(0),
                  "showair": nbt.Byte(0), "showboundingbox": nbt.Byte(0), "integrity": 1.0, "seed": 0})

    def mobs(self, points):
        for (x, y, z) in points:
            self.marker(x, y, z, "mob")

    # ----- запись -----
    def save(self, root):
        palette, index = [], {}
        blocks = []
        for (x, y, z), (state, tag) in sorted(self.blocks.items()):
            if state not in index:
                index[state] = len(palette)
                name, props = state, {}
                if "[" in state:
                    name, rest = state[:-1].split("[", 1)
                    props = dict(p.split("=") for p in rest.split(","))
                entry = {"Name": name}
                if props:
                    entry["Properties"] = props
                palette.append(entry)
            b = {"pos": [x, y, z], "state": index[state]}
            if tag:
                b["nbt"] = tag
            blocks.append(b)
        out = {"DataVersion": DATA_VERSION, "size": [self.w, self.h, self.d], "palette": palette,
               "blocks": blocks, "entities": []}
        path = os.path.join(root, "data", NS, "structure", "rift", THEME, self.name + ".nbt")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        nbt.write(path, out)
        return path

    def check(self):
        """Проход — стена, за ней внутри помещения свободно; метки внутри помещения."""
        for (x, y, z, facing) in self.doors:
            dx, dz = DIRS[facing]
            inner = (x - dx, z - dz)
            assert inner in self.interior, (self.name, "проход не у помещения", x, z, facing)
            for s in (-1, 0, 1):
                lat = (1, 0) if dx == 0 else (0, 1)
                for yy in range(y, y + 4):
                    ix, iz = inner[0] + lat[0] * s, inner[1] + lat[1] * s
                    st = self.get(ix, yy, iz)
                    assert st is None or "structure_block" in st, (self.name, "проход закрыт изнутри", ix, yy, iz, st)
            # Наружная сторона прохода — край шаблона: соседний кусок встанет вплотную
            ox, oz = x + dx, z + dz
            assert not (0 <= ox < self.w and 0 <= oz < self.d), (self.name, "проход не на краю шаблона", x, z, facing)


def lantern_ceiling(t, y, step=5, offset=2):
    for (x, z) in t.interior:
        if (x - offset) % step == 0 and (z - offset) % step == 0 and t.get(x, y, z) is not None:
            t.set(x, y, z, L)


def floor_grid(t, step=6, offset=0):
    for (x, z) in t.interior:
        if t.get(x, 0, z) == F and ((x - offset) % step == 0 or (z - offset) % step == 0):
            t.set(x, 0, z, FT)


def pillar(t, x, z, y0, y1, w=1, mat=P, band=None):
    for xx in range(x - w + 1, x + w):
        for zz in range(z - w + 1, z + w):
            for y in range(y0, y1 + 1):
                t.set(xx, y, zz, band if band and y in band[0] else mat)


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
    import math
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
ROOMS = [(hall_great, 3), (arena_pit, 2), (gallery, 3), (tower_shaft, 2), (forge_l, 3), (crossroads, 2), (vault, 2)]
CORRIDORS = [(corridor_straight, 4), (corridor_long, 2), (corridor_l, 3), (corridor_t, 2), (corridor_cross, 1),
             (corridor_stairs, 2), (corridor_bridge, 2)]


def pool(root, name, entries):
    path = os.path.join(root, "data", NS, "worldgen", "template_pool", "rift", THEME, name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = {"fallback": "minecraft:empty", "elements": [
        {"weight": w, "element": {"element_type": "minecraft:single_pool_element",
                                  "location": f"{NS}:rift/{THEME}/{t}", "projection": "rigid",
                                  "processors": "minecraft:empty"}} for t, w in entries]}
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)


def main(root):
    built = {}
    for fn, _ in [(start_hall, 1), (boss_citadel, 1)] + ROOMS + CORRIDORS:
        t = fn()
        t.check()
        t.save(root)
        built[fn] = t
        print(f"{t.name:18s} {t.w:2d}x{t.h:2d}x{t.d:2d} блоков {len(t.blocks):5d} проходов {len(t.doors)}")
    pool(root, "start", [("start_hall", 1)])
    pool(root, "rooms", [(built[fn].name, w) for fn, w in ROOMS])
    pool(root, "corridors", [(built[fn].name, w) for fn, w in CORRIDORS])
    pool(root, "boss", [("boss_citadel", 1)])


if __name__ == "__main__":
    main(sys.argv[1])
