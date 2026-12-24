"""
Общая часть комнат разломов: шаблон структуры, проходы и метки, вырезание зал по объёму, проверки.
Темы — castellan.py, askadar.py, malkhor.py; собрать всё — build.py.

Соглашения (их же читает код мода, rift/RiftJigsaw):
- проход — jigsaw-блок в плоскости стены на уровне ног, лицом наружу, имя и цель «moon_dark:door»;
  если к нему ничего не пристыковалось, он становится стеной (final_state), дыр в пустоту нет;
  состыкованные проходы 3 × 4 код прорезает сам после сборки;
- двери комнат ведут в пул коридоров, двери коридоров — в пул комнат: зал — коридор — зал;
- зал босса (пул boss) код ставит отдельно: к свободному проходу коридора, самому дальнему от начала;
- метки — структурные блоки DATA: «kind:<вид>», «mob», «boss», «chest», «exit».
"""
import json
import math
import os
import random
import sys
from collections import deque

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbt  # noqa: E402

NS = "moon_dark"
DATA_VERSION = 3955  # 1.21.1
DIRS = {"north": (0, -1), "south": (0, 1), "west": (-1, 0), "east": (1, 0)}
CHAIN = "minecraft:chain[axis=y,waterlogged=false]"
AROUND = [(x, y, z) for x in (-1, 0, 1) for y in (-1, 0, 1) for z in (-1, 0, 1) if x or y or z]


class Theme:
    """Тема: имя, стена за непристыкованным проходом, рама прохода и перемычка."""

    def __init__(self, name, wall, frame, lintel):
        self.name, self.wall, self.frame, self.lintel = name, wall, frame, lintel

    def id(self, form):
        return f"{NS}:{form}"

    @property
    def rooms(self):
        return f"{NS}:rift/{self.name}/rooms"

    @property
    def corridors(self):
        return f"{NS}:rift/{self.name}/corridors"


def stairs(block, facing, half="bottom"):
    return f"{block}[facing={facing},half={half},shape=straight,waterlogged=false]"


def slab(block, kind="bottom"):
    return f"{block}[type={kind},waterlogged=false]"


def pillar_state(block, axis="y"):
    return f"{block}[axis={axis}]"


# ===== Объёмы (множества клеток воздуха) =====

def box(x0, y0, z0, x1, y1, z1):
    return {(x, y, z) for x in range(x0, x1 + 1) for y in range(y0, y1 + 1) for z in range(z0, z1 + 1)}


def disc(cx, cz, r):
    n = int(r) + 1
    return {(x, z) for x in range(cx - n, cx + n + 1) for z in range(cz - n, cz + n + 1) if (x - cx) ** 2 + (z - cz) ** 2 <= (r + 0.5) ** 2}


def cylinder(cx, cz, r, y0, y1):
    return {(x, y, z) for x, z in disc(cx, cz, r) for y in range(y0, y1 + 1)}


def ellipsoid(cx, cy, cz, rx, ry, rz, y0=None):
    out = set()
    for x in range(cx - int(rx) - 1, cx + int(rx) + 2):
        for y in range(cy - int(ry) - 1 if y0 is None else y0, cy + int(ry) + 2):
            for z in range(cz - int(rz) - 1, cz + int(rz) + 2):
                if ((x - cx) / (rx + 0.5)) ** 2 + ((y - cy) / (ry + 0.5)) ** 2 + ((z - cz) / (rz + 0.5)) ** 2 <= 1:
                    out.add((x, y, z))
    return out


class Template:
    def __init__(self, theme, name, w, h, d, kind):
        self.theme, self.name, self.w, self.h, self.d, self.kind = theme, name, w, h, d, kind
        self.blocks = {}
        self.doors = []
        self.interior = set()
        self.open = False  # открыт в пустоту (мосты)
        self.rnd = random.Random(f"{theme.name}/{name}")

    # ----- блоки -----
    def set(self, x, y, z, state, tag=None):
        assert 0 <= x < self.w and 0 <= y < self.h and 0 <= z < self.d, (self.name, x, y, z)
        self.blocks[(x, y, z)] = (state, tag)

    def put(self, x, y, z, state):
        """Поставить внутри помещения: только в пустую клетку в пределах шаблона, не в стену."""
        if (x, z) in self.interior and 0 < y < self.h - 1 and self.get(x, y, z) is None:
            self.blocks[(x, y, z)] = (state, None)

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

    def shell(self, air, paint):
        """Оболочка вокруг объёма воздуха; paint(x, y, z, роль) — блок, роль: floor, wall, ceil."""
        self.interior = {(x, z) for x, _, z in air}
        self.volume = air
        solid = {(x + dx, y + dy, z + dz) for x, y, z in air for dx, dy, dz in AROUND} - air
        for (x, y, z) in sorted(solid):
            role = "floor" if (x, y + 1, z) in air else "ceil" if (x, y - 1, z) in air else "wall"
            self.set(x, y, z, paint(x, y, z, role))

    def cells(self, interior, y0, y1, wall, floor, ceil):
        """Помещение по клеткам: пол на y0 под клетками и стенами, стены до y1, потолок y1 над клетками."""
        interior = set(interior)
        walls = {(x + dx, z + dz) for x, z in interior for dx in (-1, 0, 1) for dz in (-1, 0, 1)} - interior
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

    # ----- проходы и метки -----
    def door(self, x, y, z, facing, pool):
        th = self.theme
        dx, dz = DIRS[facing]
        lat = (1, 0) if dx == 0 else (0, 1)
        for s in (-2, 2):
            for yy in range(y, y + 4):
                self.set(x + lat[0] * s, yy, z + lat[1] * s, th.frame)
        for s in range(-2, 3):
            self.set(x + lat[0] * s, y + 4, z + lat[1] * s, th.lintel)
        for s in (-1, 0, 1):
            for yy in range(y, y + 4):
                self.set(x + lat[0] * s, yy, z + lat[1] * s, th.wall)
        tag = {"id": "minecraft:jigsaw", "name": f"{NS}:door", "target": f"{NS}:door", "pool": pool,
               "joint": "aligned", "final_state": th.wall, "placement_priority": 0, "selection_priority": 0}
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
        """Метки мобов; занятая клетка — ближайшая свободная рядом, где можно стоять."""
        for (x, y, z) in points:
            near = sorted(((dx * dx + dz * dz + dy * dy * 2, dx, dy, dz) for dx in range(-4, 5) for dz in range(-4, 5) for dy in (-1, 0, 1, 2)))
            spot = next(((x + dx, y + dy, z + dz) for _, dx, dy, dz in near
                         if (x + dx, z + dz) in self.interior and self.stands(x + dx, y + dy, z + dz) and self.get(x + dx, y + dy, z + dz) is None), None)
            assert spot, (self.name, "негде поставить моба", x, y, z)
            self.marker(*spot, "mob")

    # ----- запись -----
    def save(self, root):
        palette, index, blocks = [], {}, []
        for (x, y, z), (state, tag) in sorted(self.blocks.items()):
            if state not in index:
                index[state] = len(palette)
                name, props = state, {}
                if "[" in state:
                    name, rest = state[:-1].split("[", 1)
                    props = dict(p.split("=") for p in rest.split(","))
                palette.append({"Name": name, "Properties": props} if props else {"Name": name})
            b = {"pos": [x, y, z], "state": index[state]}
            if tag:
                b["nbt"] = tag
            blocks.append(b)
        out = {"DataVersion": DATA_VERSION, "size": [self.w, self.h, self.d], "palette": palette, "blocks": blocks, "entities": []}
        path = os.path.join(root, "data", NS, "structure", "rift", self.theme.name, self.name + ".nbt")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        nbt.write(path, out)
        return path

    # ----- проверки -----
    def passable(self, x, y, z):
        st = self.get(x, y, z)
        return st is None or "structure_block" in st or "up_north" in st

    def stands(self, x, y, z):
        """Можно ли стоять ногами в клетке: сама и голова свободны, снизу опора (не стенка и не решётка)."""
        if not (self.passable(x, y, z) and self.passable(x, y + 1, z)):
            return False
        below = self.get(x, y - 1, z)
        return below is not None and self.passable(x, y - 1, z) is False and not any(
            k in below for k in ("_wall[", "_wall", "grate", "chain", "bars", "end_rod", "fence", "lightning_rod", "candle"))

    def walk(self, start):
        """Обход пешком от прохода: куда можно дойти или упасть, и откуда из этого обратно не выйти."""
        seen, back = {start}, {}
        queue = deque([start])
        while queue:
            x, y, z = at = queue.popleft()
            for dx, dz in DIRS.values():
                nx, nz = x + dx, z + dz
                step = None
                if self.stands(nx, y + 1, nz) and self.passable(x, y + 2, z):
                    step = (nx, y + 1, nz)
                elif self.passable(nx, y, nz) and self.passable(nx, y + 1, nz):
                    for down in range(0, 7):
                        if self.stands(nx, y - down, nz):
                            step = (nx, y - down, nz)
                            break
                        if not self.passable(nx, y - down - 1, nz):
                            break
                if step:
                    back.setdefault(step, set()).add(at)
                    if step not in seen:
                        seen.add(step)
                        queue.append(step)
        home, queue = {start}, deque([start])
        while queue:
            for p in back.get(queue.popleft(), ()):
                if p not in home:
                    home.add(p)
                    queue.append(p)
        return seen, seen - home

    def seal(self, mat, limit=12):
        """Засыпать щели, из которых не выбраться (у рваных краёв); много таких клеток — ошибка чертежа."""
        x, y, z, facing = self.doors[0]
        start = (x - DIRS[facing][0], y, z - DIRS[facing][1])
        for _ in range(8):
            trap = self.walk(start)[1]
            if not trap:
                return
            assert len(trap) <= limit, (self.name, "слишком много ловушек", len(trap), sorted(trap)[:4])
            for p in trap:
                if self.get(*p) is None:
                    self.set(*p, mat)

    def check(self):
        """
        Проходы на краю шаблона и свободны изнутри; из каждого прохода пешком (вверх на блок, вниз до трёх)
        достижимы все остальные проходы и метки мобов; куда можно упасть — оттуда можно выйти;
        закрытая комната не протекает в пустоту.
        """
        starts = []
        for (x, y, z, facing) in self.doors:
            dx, dz = DIRS[facing]
            inner = (x - dx, z - dz)
            assert inner in self.interior, (self.name, "проход не у помещения", x, z, facing)
            lat = (1, 0) if dx == 0 else (0, 1)
            for s in (-1, 0, 1):
                for yy in range(y, y + 4):
                    c = (inner[0] + lat[0] * s, yy, inner[1] + lat[1] * s)
                    assert self.passable(*c), (self.name, "проход закрыт изнутри", c, self.get(*c))
            assert not (0 <= x + dx < self.w and 0 <= z + dz < self.d), (self.name, "проход не на краю шаблона", x, z, facing)
            assert self.stands(inner[0], y, inner[1]), (self.name, "у прохода нет пола", inner, y)
            starts.append((inner[0], y, inner[1]))
        marks = {p: b[1]["metadata"] for p, b in self.blocks.items() if b[1] and "metadata" in b[1]}
        targets = {p for p, m in marks.items() if m in ("mob", "boss", "chest", "exit")}
        for p in targets:
            assert self.stands(*p), (self.name, "метка не на полу", p, marks[p], self.get(p[0], p[1] - 1, p[2]))
        seen, trap = self.walk(starts[0])
        for p in list(targets) + starts:
            assert p in seen, (self.name, "не дойти", p, marks.get(p, "проход"))
        assert not trap, (self.name, "ловушка: не выбраться", len(trap), sorted(trap)[:3])
        if not self.open:
            leak, queue = {starts[0]}, deque([starts[0]])
            while queue:
                x, y, z = queue.popleft()
                assert 0 < x < self.w - 1 and 0 < z < self.d - 1 and 0 < y < self.h - 1, (self.name, "дыра наружу", x, y, z)
                for dx, dy, dz in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                    p = (x + dx, y + dy, z + dz)
                    if p not in leak and self.passable(*p):
                        leak.add(p)
                        queue.append(p)
        return len(seen)


# ===== Общие детали =====

def entries(doors, depth=3):
    """Воздух перед проходами: 3 × 4 вглубь помещения."""
    out = set()
    for (x, y, z, facing) in doors:
        dx, dz = DIRS[facing]
        lat = (1, 0) if dx == 0 else (0, 1)
        for k in range(1, depth + 1):
            for s in (-1, 0, 1):
                for yy in range(y, y + 4):
                    out.add((x - dx * k + lat[0] * s, yy, z - dz * k + lat[1] * s))
    return out


def ramp(t, cx, cz, r0, r1, height, mat, square=False, under=None):
    """Винтовой подъём вдоль стены: height(угол 0…1 от севера по часовой) — высоты пола (по витку на каждую)."""
    for x in range(cx - r1 - 1, cx + r1 + 2):
        for z in range(cz - r1 - 1, cz + r1 + 2):
            r = max(abs(x - cx), abs(z - cz)) if square else math.hypot(x - cx, z - cz)
            if not (r0 <= r <= r1 + 0.5) or (x, z) not in t.interior:
                continue
            a = (math.atan2(x - cx, -(z - cz)) / math.tau) % 1
            for y in height(a):
                if y is None:
                    continue
                t.set(x, y, z, mat(x, y, z))
                if under and t.get(x, y - 1, z) is None and y > 1:
                    t.set(x, y - 1, z, under)


def wild(t, air, doors, paint, points=12):
    """
    Процедурный зал: чертёж даёт только оболочку, проходы и метки; деревья, кости, обломки, пятна пола и
    подвесы каждый раз по-новому ставит код мода (rift/RiftDecor) — по имени чертежа «wild_…».
    """
    if air is not None:
        t.shell(air | entries(doors, 4), paint)
    for d in doors:
        t.door(*d, t.theme.corridors)
    spots = sorted(p for p in ((x, 1, z) for x, z in t.interior) if t.stands(*p) and all(
        (p[0] + dx, p[2] + dz) in t.interior for dx in (-2, 0, 2) for dz in (-2, 0, 2)) and all(math.hypot(p[0] - d[0], p[2] - d[2]) > 7 for d in doors))
    picked = [min(spots, key=lambda p: math.hypot(p[0] - t.w / 2, p[2] - t.d / 2))]
    while len(picked) < points:  # каждая следующая — дальше всех от уже выбранных
        picked.append(max(spots, key=lambda p: min(math.hypot(p[0] - q[0], p[2] - q[2]) for q in picked)))
    x, y, z = picked[0]
    t.marker(x + 1, y, z, "kind:combat")
    t.mobs(picked)
    return t


def pool(root, theme, name, entries_):
    path = os.path.join(root, "data", NS, "worldgen", "template_pool", "rift", theme.name, name + ".json")
    os.makedirs(os.path.dirname(path), exist_ok=True)
    data = {"fallback": "minecraft:empty", "elements": [
        {"weight": w, "element": {"element_type": "minecraft:single_pool_element",
                                  "location": f"{NS}:rift/{theme.name}/{t}", "projection": "rigid",
                                  "processors": "minecraft:empty"}} for t, w in entries_]}
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)


def build(root, theme, start, boss, rooms, corridors):
    out = []
    names = {}
    for fn in [start, boss] + [r for r, _ in rooms] + [c for c, _ in corridors]:
        t = fn()
        walk = t.check()
        t.save(root)
        names[fn] = t.name
        out.append(t)
        print(f"{theme.name:9s} {t.name:18s} {t.w:2d}x{t.h:2d}x{t.d:2d} блоков {len(t.blocks):5d} проходов {len(t.doors)} клеток ходьбы {walk}")
    pool(root, theme, "start", [(names[start], 1)])
    pool(root, theme, "rooms", [(names[fn], w) for fn, w in rooms])
    pool(root, theme, "corridors", [(names[fn], w) for fn, w in corridors])
    pool(root, theme, "boss", [(names[boss], 1)])
    return out
