"""Снаряжение Кузни владений (правки 8): значки предметов, слои брони, модели предметов.

Четыре ступени — сумерки, тень, пустота, легат: силуэты общие, палитра своя. Чем выше ступень,
тем темнее металл и ярче акцент (у Легата — золото с фиолетом).
Запуск из корня проекта: python tools/shadow_gear/gen.py
"""
import json
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "moon_dark")
ITEM_TEX = os.path.join(ROOT, "textures", "item")
ARMOR_TEX = os.path.join(ROOT, "textures", "models", "armor")
ITEM_MODELS = os.path.join(ROOT, "models", "item")


def c(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


GRADES = {
    "dusk": {"o": c("1a1620"), "m": c("4a4556"), "l": c("767088"), "g": c("8a6ab0"), "h": c("3a2a22"), "p": c("8a6ab0")},
    "shade": {"o": c("140f1a"), "m": c("3a3048"), "l": c("62527a"), "g": c("a060f0"), "h": c("2a1e2e"), "p": c("c58af7")},
    "void": {"o": c("0a080e"), "m": c("23202d"), "l": c("444058"), "g": c("c070ff"), "h": c("1a1420"), "p": c("e8b8ff")},
    "legate": {"o": c("08060a"), "m": c("1e1a24"), "l": c("4a4058"), "g": c("d8a840"), "h": c("2a1a10"), "p": c("b060ff")},
}

ART = {
    "sword": [
        "................",
        ".............oo.",
        "............olgo",
        "...........olmo.",
        "..........olmo..",
        ".........olmo...",
        "........olmo....",
        ".......olmo.....",
        "..oo..olmo......",
        "..ogoolmo.......",
        "...oggmo........",
        "....ohgo........",
        "...ohoogo.......",
        "..oho..oo.......",
        ".opo............",
        ".oo.............",
    ],
    "axe": [
        "................",
        "....ooooo.......",
        "...ogllmmo......",
        "..oglmmmmo......",
        "..olmmmmoho.....",
        "..olmmmohho.....",
        "..ogmmmoho......",
        "...ogooho.......",
        "....o.oho.......",
        "......oho.......",
        ".....oho........",
        ".....oho........",
        "....oho.........",
        "....oho.........",
        "...opo..........",
        "...oo...........",
    ],
    "helmet": [
        "................",
        "................",
        "................",
        ".....oooooo.....",
        "....ollllllo....",
        "...olmmggmmlo...",
        "...olmmmmmmlo...",
        "...olmoooomlo...",
        "...olmo..omlo...",
        "...ogmo..omgo...",
        "...oooo..oooo...",
        "................",
        "................",
        "................",
        "................",
        "................",
    ],
    "chestplate": [
        "................",
        "................",
        "..oooo....oooo..",
        ".ollmoooooomllo.",
        ".olmmlllllmmmlo.",
        ".olmmmmggmmmmlo.",
        ".oooomgmmgmoooo.",
        "....olmggmlo....",
        "....olmmmmlo....",
        "....olmggmlo....",
        "....olmmmmlo....",
        "....ollllllo....",
        "....oooooooo....",
        "................",
        "................",
        "................",
    ],
    "leggings": [
        "................",
        "................",
        "....oooooooo....",
        "....ollggllo....",
        "....olmmmmlo....",
        "....olmooolo....",
        "....olmo.olo....",
        "....olmo.olo....",
        "....ogmo.ogo....",
        "....olmo.olo....",
        "....olmo.olo....",
        "....oooo.ooo....",
        "................",
        "................",
        "................",
        "................",
    ],
    "boots": [
        "................",
        "................",
        "................",
        "................",
        "................",
        "................",
        "...oooo..oooo...",
        "...olmo..olmo...",
        "...olmo..olmo...",
        "...ogmo..ogmo...",
        "..oolmo.oolmo...",
        ".ollmmo.ollmmo..",
        ".oooooo.oooooo..",
        "................",
        "................",
        "................",
    ],
}


def icon(grade, piece):
    pal = GRADES[grade]
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    rnd = random.Random(hash((grade, piece)) & 0xFFFF)
    for y, row in enumerate(ART[piece]):
        for x, ch in enumerate(row):
            if ch == ".":
                continue
            col = pal[ch]
            if ch == "m" and rnd.random() < 0.15:
                col = pal["l"]
            img.putpixel((x, y), col)
    # У старших ступеней — искра на акценте
    if grade in ("void", "legate"):
        for y, row in enumerate(ART[piece]):
            x = row.find("g")
            if x >= 0:
                img.putpixel((x, y), pal["p"])
                break
    img.save(os.path.join(ITEM_TEX, f"{grade}_{piece}.png"))


# ===== Слои брони 64 × 32 (раскладка ванильной брони) =====

def face(img, pal, x0, y0, w, h, rnd, accent_rows=(), edge=True):
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            col = pal["m"] if rnd.random() > 0.2 else pal["l"]
            if edge and (x in (x0, x0 + w - 1) or y in (y0, y0 + h - 1)):
                col = pal["o"]
            img.putpixel((x, y), col)
    for ry in accent_rows:
        if 0 <= ry < h:
            for x in range(x0 + 1, x0 + w - 1):
                img.putpixel((x, y0 + ry), pal["g"])


def cube(img, pal, u, v, w, h, d, rnd, front_accent=()):
    """Развёртка куба w × h × d от (u, v): верх/низ, затем правая, перед, левая, зад."""
    face(img, pal, u + d, v, w, d, rnd)
    face(img, pal, u + d + w, v, w, d, rnd)
    face(img, pal, u, v + d, d, h, rnd)
    face(img, pal, u + d, v + d, w, h, rnd, front_accent)
    face(img, pal, u + d + w, v + d, d, h, rnd)
    face(img, pal, u + d + w + d, v + d, w, h, rnd)


def armor_layers(grade):
    pal = GRADES[grade]
    rnd = random.Random(len(grade) * 97)
    l1 = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    # Шлем: голова 8×8×8, прорезь забрала и акцент над ней
    cube(l1, pal, 0, 0, 8, 8, 8, rnd)
    for x in range(9, 15):
        l1.putpixel((x, 12), pal["o"])
        l1.putpixel((x, 10), pal["g"])
    # Нагрудник: тело 8×12×4 — руна на груди
    cube(l1, pal, 16, 16, 8, 12, 4, rnd, front_accent=(2,))
    for (x, y) in ((23, 23), (24, 24), (23, 25), (24, 25), (23, 26)):
        l1.putpixel((x, y), pal["g"])
    # Наплечники: рука 4×12×4, светлее сверху
    cube(l1, pal, 40, 16, 4, 12, 4, rnd, front_accent=(3,))
    # Ботинки: нижние 5 рядов ноги 4×12×4
    for y in range(16, 27):
        for x in range(0, 16):
            pass
    for x in range(0, 16):
        for y in range(27, 32):
            l1.putpixel((x, y), pal["o"] if y in (27, 31) else (pal["m"] if rnd.random() > 0.25 else pal["l"]))
    for x in range(4, 8):
        l1.putpixel((x, 28), pal["g"])
    l1.save(os.path.join(ARMOR_TEX, f"{grade}_layer_1.png"))

    l2 = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    # Поножи: нога 4×12×4 целиком, кроме ступни
    cube(l2, pal, 0, 16, 4, 12, 4, rnd, front_accent=(4,))
    for x in range(0, 16):
        for y in range(29, 32):
            l2.putpixel((x, y), (0, 0, 0, 0))
    # Пояс: верхние ряды тела
    for x in range(16, 40):
        for y in range(20, 23):
            l2.putpixel((x, y), pal["o"] if y == 22 else pal["l"])
    for x in range(22, 26):
        l2.putpixel((x, 21), pal["g"])
    l2.save(os.path.join(ARMOR_TEX, f"{grade}_layer_2.png"))


def item_model(grade, piece):
    parent = "minecraft:item/handheld" if piece in ("sword", "axe") else "minecraft:item/generated"
    with open(os.path.join(ITEM_MODELS, f"{grade}_{piece}.json"), "w", encoding="utf-8") as f:
        json.dump({"parent": parent, "textures": {"layer0": f"moon_dark:item/{grade}_{piece}"}}, f, indent=2)


def main():
    os.makedirs(ARMOR_TEX, exist_ok=True)
    for g in GRADES:
        for p in ART:
            icon(g, p)
            item_model(g, p)
        armor_layers(g)
    print("ok")


if __name__ == "__main__":
    main()
