"""Текстуры Осколков Печати и Печати Повышения (16×16). Запуск: python gen.py <src/main/resources>."""
import os
import sys
from PIL import Image

# Осколок: косой кристалл с гранями и сердцевиной цвета темы
SHARD = [
    "................",
    "..........#.....",
    ".........#a#....",
    "........#aab#...",
    ".......#aabb#...",
    "......#aacbb#...",
    ".....#aaccbb#...",
    "....#aaccbbd#...",
    "....#acccbdd#...",
    "...#aaccbbdd#...",
    "...#acccbbd#....",
    "...#aacbbdd#....",
    "....#acbbd#.....",
    "....#aabd#......",
    ".....####.......",
    "................",
]

THEMES = {
    # обводка, свет, сердцевина, тень, глубокая тень
    "castellan": ((70, 60, 40), (255, 255, 250), (90, 200, 255), (220, 214, 200), (205, 165, 60)),
    "askadar": ((90, 60, 10), (255, 245, 190), (255, 196, 70), (230, 200, 120), (170, 110, 30)),
    "malkhor": ((25, 10, 40), (200, 160, 255), (138, 60, 240), (90, 40, 150), (40, 15, 70)),
}


def shard(colors):
    outline, light, core, shade, deep = colors
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    lut = {"#": outline, "a": light, "c": core, "b": shade, "d": deep}
    for y, row in enumerate(SHARD):
        for x, ch in enumerate(row):
            if ch in lut:
                img.putpixel((x, y), lut[ch] + (255,))
    img.putpixel((9, 4), (255, 255, 255, 255))
    img.putpixel((8, 5), (255, 255, 255, 255))
    return img


def seal():
    """Круглая печать: золотой обод, мраморное поле, в центре солнце и три цвета тем."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    cx = cy = 7.5
    for y in range(16):
        for x in range(16):
            r = ((x - cx) ** 2 + (y - cy) ** 2) ** 0.5
            if r <= 7.4:
                if r > 6.3:
                    c = (120, 80, 20)
                elif r > 5.2:
                    c = (235, 185, 65) if y > 7 else (255, 215, 105)
                else:
                    c = (240, 236, 226)
                img.putpixel((x, y), c + (255,))
    # солнце: диск 4×4 и восемь лучей
    sun, ray = (225, 165, 40), (200, 140, 30)
    for y in range(6, 10):
        for x in range(6, 10):
            if (x in (6, 9)) and (y in (6, 9)):
                continue
            img.putpixel((x, y), sun + (255,))
    img.putpixel((7, 7), (255, 240, 170, 255))
    for (x, y) in [(7, 4), (8, 4), (7, 11), (8, 11), (4, 7), (4, 8), (11, 7), (11, 8),
                   (5, 5), (10, 5), (5, 10), (10, 10)]:
        img.putpixel((x, y), ray + (255,))
    # три капли цвета тем на ободе
    for (x, y), c in [((7, 1), (90, 200, 255)), ((2, 11), (255, 196, 70)), ((12, 11), (138, 60, 240))]:
        img.putpixel((x, y), c + (255,))
        img.putpixel((x + 1, y), c + (255,))
    # лента снизу
    for (x, y) in [(5, 14), (6, 15), (10, 14), (9, 15)]:
        img.putpixel((x, y), (150, 40, 40, 255))
    return img


def main(root):
    out = os.path.join(root, "assets", "moon_dark", "textures", "item")
    os.makedirs(out, exist_ok=True)
    for theme, colors in THEMES.items():
        shard(colors).save(os.path.join(out, f"seal_shard_{theme}.png"))
    seal().save(os.path.join(out, "promotion_seal.png"))


if __name__ == "__main__":
    main(sys.argv[1])
