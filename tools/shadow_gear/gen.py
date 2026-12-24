"""Снаряжение Кузни владений (правки 8): значки предметов, слои брони, модели предметов.

Четыре ступени — сумерки, тень, пустота, легат: рисунки в art.py, у каждой ступени свой силуэт и палитра.
Чем выше ступень, тем темнее металл и ярче акцент (у Легата — золото с фиолетом).
Запуск из корня проекта: python tools/shadow_gear/gen.py
"""
import json
import os
import random

from PIL import Image

from art import ART, rows

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "moon_dark")
ITEM_TEX = os.path.join(ROOT, "textures", "item")
ARMOR_TEX = os.path.join(ROOT, "textures", "models", "armor")
ITEM_MODELS = os.path.join(ROOT, "models", "item")


def c(h):
    h = h.lstrip("#")
    return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), 255)


# o — контур, m — металл от тени к блику, g — акцент (тень, тело, блик), p — свечение, h — рукоять (тень, свет)
GRADES = {
    "dusk": {"o": c("17131d"), "m": [c(x) for x in ("2c2836", "3f3a4c", "565166", "787189", "a8a2ba")],
             "g": [c(x) for x in ("4d3a6b", "7a5ca3", "a98bd0")], "p": c("c4a8ec"), "h": [c("33251f"), c("59412f")]},
    "shade": {"o": c("120c19"), "m": [c(x) for x in ("221a2e", "33284a", "4a3b68", "6b578f", "9c86c4")],
              "g": [c(x) for x in ("5a2590", "8d42d8", "c07dff")], "p": c("e2b5ff"), "h": [c("251a2b"), c("463050")]},
    "void": {"o": c("07060b"), "m": [c(x) for x in ("131119", "1f1c2a", "302b41", "4a4363", "7a6f9e")],
             "g": [c(x) for x in ("5c1fa0", "9a3bf2", "cf86ff")], "p": c("f0d2ff"), "h": [c("17121d"), c("332840")]},
    "legate": {"o": c("080509"), "m": [c(x) for x in ("141019", "211b29", "332a40", "51436a", "82719f")],
               "g": [c(x) for x in ("85501c", "cf9a35", "ffe08a")], "p": c("b765ff"), "h": [c("2a1709"), c("5a3417")]},
}


def color(pal, ch):
    if ch in "12345":
        return pal["m"][int(ch) - 1]
    if ch in "kgG":
        return pal["g"]["kgG".index(ch)]
    if ch in "hH":
        return pal["h"]["hH".index(ch)]
    return pal["p"] if ch == "P" else pal["o"]


def icon(grade, piece):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows(piece, grade)):
        for x, ch in enumerate(row):
            if ch != ".":
                img.putpixel((x, y), color(GRADES[grade], ch))
    img.save(os.path.join(ITEM_TEX, f"{grade}_{piece}.png"))


# ===== Слои брони 64 × 32 (раскладка ванильной брони) =====

def plate(img, pal, x0, y0, w, h, rnd, light=0, bands=(), rune=None):
    """Грань доспеха: светлее сверху и слева, темнее к низу; пояски акцента и шов под ними."""
    for y in range(h):
        for x in range(w):
            t = 3.2 + light - 2.0 * y / max(1, h - 1) - (0.7 if x == w - 1 else 0) + (0.6 if x == 0 else 0) + rnd.uniform(-0.35, 0.35)
            col = pal["m"][max(0, min(4, round(t)))]
            if y == h - 1:
                col = pal["o"]
            if y in bands:
                col = pal["g"][2 if x == 1 else 0 if x == w - 1 else 1]
            elif y - 1 in bands:
                col = pal["o"]
            img.putpixel((x0 + x, y0 + y), col)
    for x, y, ch in rune or ():
        img.putpixel((x0 + x, y0 + y), color(pal, ch))


def cube(img, pal, u, v, w, h, d, rnd, bands=(), rune=None):
    """Развёртка куба w × h × d от (u, v): верх/низ, затем правая, перед, левая, зад."""
    plate(img, pal, u + d, v, w, d, rnd, light=0.6)
    plate(img, pal, u + d + w, v, w, d, rnd, light=-1.5)
    plate(img, pal, u, v + d, d, h, rnd, bands=bands)
    plate(img, pal, u + d, v + d, w, h, rnd, light=0.3, bands=bands, rune=rune)
    plate(img, pal, u + d + w, v + d, d, h, rnd, light=-0.4, bands=bands)
    plate(img, pal, u + d + w + d, v + d, w, h, rnd, light=-0.2, bands=bands)


def art(text):
    return [(x, y, ch) for y, row in enumerate(text.split("/")) for x, ch in enumerate(row) if ch != "."]


# Лицевые рисунки: шлем 8 × 8 и нагрудник 8 × 12
VISOR = {
    "dusk": art("......../......../...kk.../gggggggg/3oooooo2/3oHHHHo2/3oHHHHo2/33oooo22"),
    "shade": art("..g..g../.gG..Gg./..gggg../5kgggGk3/4oooooo2/4oPooPo2/43ogko22/.33oo22."),
    "void": art("...PP.../...PP.../..5PP4../Gk5PP4kG/4oooooo2/4PPooPP2/43oGGo22/.3oPPo2."),
    "legate": art("gG.PP.Gg/gggPPggg/kgggggkk/5444g332/4oooooo2/4oPooPo2/4gogkog2/gg.oo.kg"),
}
CHEST = {
    "dusk": art("5.HHHH.3/......../...kk.../..kGgk../...kk.../......../......../......../gggGgggk/ooooooo."),
    "shade": art("g.HHHH.g/gg....gg/.gg..gg./..gGgg../..gPPg../...gg.../..g..g../......../ggGPPggk/oooooooo"),
    "void": art("P.HHHH.P/PP....PP/.PP..PP./..PPPP../..PPPP../...PP.../...PP.../..G..G../kgGPPGgk/oooooooo"),
    "legate": art("gHHHHHHg/Gg.gg.gG/.gggggg./..gPPg../..gPPg../..gGgk../.g.gk.g./g......g/gGgPPggk/oooooooo"),
}


def armor_layers(grade):
    pal = GRADES[grade]
    rnd = random.Random(len(grade) * 97)
    l1 = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    cube(l1, pal, 0, 0, 8, 8, 8, rnd, bands=(3,), rune=VISOR[grade])
    cube(l1, pal, 16, 16, 8, 12, 4, rnd, bands=(8,), rune=CHEST[grade])
    # Наплечник в три пластины и наруч
    cube(l1, pal, 40, 16, 4, 12, 4, rnd, bands=(3, 9))
    if grade in ("void", "legate"):
        for x in (45, 46):
            l1.putpixel((x, 22), pal["p"])
    # Ботинки: нижние 5 рядов ноги 4 × 12 × 4
    for x in range(16):
        for y in range(27, 32):
            col = pal["g"][2 if x % 4 == 1 else 1] if y == 27 else pal["o"] if y in (28, 31) else pal["m"][max(0, 3 - (y - 29) - (x > 7) + (x % 4 == 0))]
            l1.putpixel((x, y), col)
    l1.save(os.path.join(ARMOR_TEX, f"{grade}_layer_1.png"))

    l2 = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    # Поножи: нога 4 × 12 × 4 до ступни, наколенник поясом
    cube(l2, pal, 0, 16, 4, 12, 4, rnd, bands=(5,))
    for x in range(16):
        for y in range(29, 32):
            l2.putpixel((x, y), (0, 0, 0, 0))
    # Пояс с пряжкой
    for x in range(16, 40):
        l2.putpixel((x, 28), pal["g"][1 + (x % 5 == 0)])
        l2.putpixel((x, 29), pal["m"][2])
        l2.putpixel((x, 30), pal["m"][1])
        l2.putpixel((x, 31), pal["o"])
    for x in (23, 24):
        l2.putpixel((x, 28), pal["p"])
        l2.putpixel((x, 29), pal["g"][2])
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
