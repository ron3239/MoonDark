"""Факел Чистилища: перекраска текстуры, анимированное пламя, модели «горит» и «погас».

python tools/purgatory_torch/gen.py
"""
import json
import math
import pathlib
import re

from PIL import Image

ROOT = pathlib.Path(__file__).resolve().parents[2] / 'src/main/resources/assets/moon_dark'
STEEL = [(18, 14, 26), (40, 33, 54), (70, 60, 92), (112, 98, 142), (160, 146, 190)]
WOOD = [(22, 14, 26), (44, 28, 48), (66, 44, 70)]
FIRE = [(58, 12, 104), (104, 32, 176), (158, 74, 232), (206, 140, 255), (244, 222, 255)]


def ramp(colors, t):
    t = max(0.0, min(1.0, t)) * (len(colors) - 1)
    i = min(int(t), len(colors) - 2)
    return tuple(round(a + (b - a) * (t - i)) for a, b in zip(colors[i], colors[i + 1]))


def recolor():
    path = ROOT / 'textures/block/flame.png'
    im = Image.open(path).convert('RGBA')
    px = im.load()
    if im.info.get('MoonDark') == 'purgatory':
        return
    for y in range(im.height):
        for x in range(im.width):
            r, g, b, a = px[x, y]
            if not a:
                continue
            light = (r * .3 + g * .59 + b * .11) / 255
            if r > g + 12 and r < 110:
                color = ramp(WOOD, light * 3.2)
            elif max(r, g, b) - min(r, g, b) > 40:  # цветная разметка шаблона Blockbench
                color = ramp(STEEL, .35)
            else:
                color = ramp(STEEL, light * 1.15)
            px[x, y] = (*color, a)
    from PIL.PngImagePlugin import PngInfo
    mark = PngInfo()
    mark.add_text('MoonDark', 'purgatory')
    im.save(path, pnginfo=mark)


def flame(frames=12):
    im = Image.new('RGBA', (16, 16 * frames))
    px = im.load()
    for f in range(frames):
        t = 2 * math.pi * f / frames
        tall = 14.2 + 1.3 * math.sin(t) + .7 * math.sin(2 * t + 1)
        for y in range(16):
            h = (15.5 - y) / tall  # 0 у чаши, 1 на острие
            if h > 1:
                continue
            sway = 1.9 * h * math.sin(t + h * 4.2) + .7 * h * math.sin(2 * t - h * 7)
            width = 4.3 * (1 - h) ** .75 * (.62 + 1.25 * math.sqrt(h) * (1 - h * .55)) + .35
            for x in range(16):
                d = abs(x + .5 - 8 - sway) / width
                if d < 1:
                    heat = (1 - d) * 1.15 + (1 - h) * .3 - .12
                    px[x, y + 16 * f] = (*ramp(FIRE, round(heat * 5) / 5), 255)
    im.save(ROOT / 'textures/block/purgatory_fire.png')
    (ROOT / 'textures/block/purgatory_fire.png.mcmeta').write_text(
        json.dumps({'animation': {'frametime': 2, 'interpolate': False}}) + '\n', encoding='utf8')


def models():
    path = ROOT / 'models/block/flame.json'
    base = json.loads(path.read_text(encoding='utf8'))
    lit = dict(base, render_type='cutout', textures=dict(base['textures'], fire='moon_dark:block/purgatory_fire'))
    glow = {'block_light': 15, 'sky_light': 15}
    planes = []
    for angle in (45, -45):
        planes.append({
            'from': [2, 14, 12], 'to': [14, 27, 12], 'shade': False, 'neoforge_data': glow,
            'rotation': {'angle': angle, 'axis': 'y', 'origin': [8, 16, 12]},
            'faces': {side: {'uv': [0, 0, 16, 16], 'texture': '#fire'} for side in ('north', 'south')}})
    lit['elements'] = base['elements'] + planes
    (ROOT / 'models/block/flame_lit.json').write_text(json.dumps(lit, separators=(',', ':')) + '\n', encoding='utf8')
    text = path.read_text(encoding='utf8')
    path.write_text(re.sub(r'"render_type": "translucent"', '"render_type": "cutout"', text), encoding='utf8')
    variants = {}
    for i, facing in enumerate(('north', 'east', 'south', 'west')):
        for on in (True, False):
            variants[f'facing={facing},lit={str(on).lower()}'] = {
                'model': 'moon_dark:block/flame' + ('_lit' if on else ''), 'y': 90 * i}
    (ROOT / 'blockstates/flame.json').write_text(json.dumps({'variants': variants}, indent=2) + '\n', encoding='utf8')


recolor()
flame()
models()
