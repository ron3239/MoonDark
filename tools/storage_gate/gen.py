"""
Пелена Врат Склада: тёмная луна в кольце затмения, вокруг закручивается пустота. Проём 3 × 3 блока,
16 пикселей на блок — та же плотность, что у остальных блоков. Анимация замкнута.
Запуск: python tools/storage_gate/gen.py src/main/resources/assets/moon_dark/textures/block
"""
import json
import math
import random
import sys

import numpy as np
from PIL import Image

N, FRAMES = 48, 24
PAL = [(9, 5, 17), (17, 9, 31), (29, 15, 52), (47, 24, 83), (72, 38, 124), (106, 60, 172), (150, 98, 220), (201, 166, 255), (240, 226, 255)]
BAYER = np.array([[0, 2], [3, 1]]) / 4 - 0.375


def frame(t, stars):
    y, x = np.mgrid[0:N, 0:N] + 0.5
    dx, dy = x - N / 2, y - N / 2
    r, a = np.hypot(dx, dy), np.arctan2(dy, dx)
    turn = math.tau * t
    # Рукава: логарифмическая спираль, два слоя идут с разной скоростью (целое число оборотов — петля)
    arms = np.sin(3 * a + 5.2 * np.log(r + 3) + turn)
    fine = np.sin(5 * a - 7.5 * np.log(r + 4) + 2 * turn + 1.3) * 0.5 + np.sin(2 * a + r * 0.55 - turn) * 0.35
    v = 2.1 + 1.35 * arms + 0.8 * fine
    v += 2.4 * np.exp(-((r - 12.5) / 3.4) ** 2)                      # свечение вокруг затмения
    v -= 1.6 * np.clip((np.maximum(abs(dx), abs(dy)) - 18) / 6, 0, 1)  # к арке темнеет
    v += BAYER[(y.astype(int) % 2), (x.astype(int) % 2)] * 0.7
    # Луна: чёрный диск, светлый серп слева сверху
    disc = r < 10
    crescent = disc & (np.hypot(dx - 2.6, dy - 2.2) > 9.3)
    v = np.where(disc, 0.2 + 0.5 * (np.sin(dx * 0.9 + 2) * np.cos(dy * 0.8) > 0.55), v)
    v = np.where(crescent, 7 + 0.45 * math.sin(turn), v)
    v = np.where((r >= 10) & (r < 11), 5.6 + 0.8 * np.sin(2 * a + turn), v)
    img = np.array(PAL, np.uint8)[np.clip(np.rint(v), 0, len(PAL) - 1).astype(int)]
    for sx, sy, phase, speed in stars:
        k = math.sin(math.tau * (t * speed + phase))
        if k > 0.35:
            img[sy, sx] = PAL[8 if k > 0.85 else 7]
    return img


def main(out):
    rnd = random.Random(41)
    stars = []
    while len(stars) < 26:
        x, y = rnd.randrange(1, N - 1), rnd.randrange(1, N - 1)
        if math.hypot(x - N / 2, y - N / 2) > 13:
            stars.append((x, y, rnd.random(), rnd.choice((1, 1, 2))))
    sheet = np.concatenate([frame(i / FRAMES, stars) for i in range(FRAMES)])
    Image.fromarray(sheet).save(f"{out}/storage_gate_veil.png", optimize=True)
    with open(f"{out}/storage_gate_veil.png.mcmeta", "w") as f:
        json.dump({"animation": {"width": N, "height": N, "frametime": 3, "interpolate": True}}, f)


if __name__ == "__main__":
    main(sys.argv[1])
