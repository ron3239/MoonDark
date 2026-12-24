"""Лут-таблицы сундуков разлома: data/moon_dark/loot_table/chests/rift/<стадия>/<вид>.json

Виды: supplies — припасы, arms — оружие и броня, arcane — книги и зелья, riches — ценности,
<тема> — клад темы (castellan, askadar, malkhor). Стадию выбирает RiftDungeon.lootTier: стадия разлома
и шанс на следующую за глубину. Жемчужин Пустоты здесь нет: они достаются только Монарху.
Все числа — TODO(balance). Запуск: python tools/rift_loot/gen.py
"""
import json
import shutil
from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / 'src/main/resources/data/moon_dark/loot_table/chests/rift'
STAGES = ['scratch', 'crack', 'cleft', 'chasm', 'abyss']


def name(item):
    return item if ':' in item else 'minecraft:' + item


def count(a, b=None):
    return [] if (a, b) in ((1, None), (1, 1)) else [{'function': 'minecraft:set_count', 'count': a if b in (None, a) else {'type': 'minecraft:uniform', 'min': a, 'max': b}}]


def item(i, w, a=1, b=None, *functions):
    return {'type': 'minecraft:item', 'name': name(i), 'weight': w, **({'functions': f} if (f := count(a, b) + list(functions)) else {})}


def tag(t, w, a=1, b=None):
    """Общий тег: вещи других модов попадают в добычу сами."""
    return {'type': 'minecraft:tag', 'name': t, 'expand': True, 'weight': w, **({'functions': f} if (f := count(a, b)) else {})}


def nothing(w):
    return {'type': 'minecraft:empty', 'weight': w}


def levels(a, b, treasure=False):
    return {'function': 'minecraft:enchant_with_levels', 'levels': {'type': 'minecraft:uniform', 'min': a, 'max': b},
            **({} if treasure else {'options': '#minecraft:on_random_loot'})}


def worn():
    return {'function': 'minecraft:set_damage', 'damage': {'type': 'minecraft:uniform', 'min': 0.35, 'max': 0.95}}


def potion(i, p, w, a=1, b=None):
    return item(i, w, a, b, {'function': 'minecraft:set_potion', 'id': 'minecraft:' + p})


def pool(rolls, *entries):
    a, b = rolls if isinstance(rolls, tuple) else (rolls, rolls)
    return {'rolls': a if a == b else {'type': 'minecraft:uniform', 'min': a, 'max': b}, 'entries': [e for e in entries if e['weight'] > 0]}


def bottles(t):
    return pool(1, item('experience_bottle', 1, 2 + 2 * t, 5 + 3 * t))


# Материал снаряжения по стадиям: (лёгкий, вес), (тяжёлый, вес)
GEAR = [[('iron', 5), ('golden', 3)], [('iron', 6), ('diamond', 1)], [('iron', 3), ('diamond', 4)], [('diamond', 6), ('netherite', 1)], [('diamond', 4), ('netherite', 3)]]
ENCHANT = [(5, 12), (10, 20), (18, 28), (25, 35), (30, 39)]


def supplies(t):
    return [pool((3 + t // 2, 5 + t // 2), item('bread', 5 - t, 3, 6), item('cooked_beef', 5, 3, 6 + t), item('golden_carrot', 2 + t, 2, 5 + t), item('golden_apple', 1 + t, 1, 1 + t // 2),
                 item('arrow', 5, 8 + 4 * t, 16 + 8 * t), item('spectral_arrow', 1 + t, 4, 10), item('torch', 4, 8, 20), item('ender_pearl', 1 + t, 1, 2 + t // 2), item('cobweb', 1, 1, 3)),
            pool((1, 2), potion('potion', 'strong_healing' if t > 1 else 'healing', 4, 1, 1), potion('potion', 'strong_regeneration' if t > 2 else 'regeneration', 2),
                 potion('potion', 'long_strength' if t > 1 else 'strength', 2), potion('splash_potion', 'healing', 2), potion('potion', 'long_fire_resistance', 1 + t)),
            pool(1, item('totem_of_undying', t - 1 if t > 1 else 0), item('enchanted_golden_apple', 1 if t > 2 else 0), nothing(12)), bottles(t)]


def arms(t):
    e = levels(*ENCHANT[t])
    weapons = [item(f'{m}_{k}', w, 1, None, e, worn()) for m, w in GEAR[t] for k in ('sword', 'axe', 'pickaxe')]
    armor = [item(f'{m}_{k}', w, 1, None, e, worn()) for m, w in GEAR[t] for k in ('helmet', 'chestplate', 'leggings', 'boots')]
    return [pool((1, 1 + (t + 1) // 2), *weapons, item('bow', 4, 1, None, e, worn()), item('crossbow', 4, 1, None, e, worn()), item('trident', t, 1, None, e, worn()), item('mace', 1 if t > 3 else 0)),
            pool((1, 1 + (t + 1) // 2), *armor, item('shield', 3)),
            pool((1, 2), tag('c:ingots/iron', 5, 3 + t, 7 + 2 * t), tag('c:ingots/gold', 3, 2 + t, 5 + 2 * t), item('arrow', 4, 10, 24), item('breeze_rod', t, 1, 3)), bottles(t)]


def arcane(t):
    return [pool((1 + t // 2, 2 + t // 2), item('book', 6, 1, None, levels(*ENCHANT[t], treasure=t > 2))),
            pool((2, 4), item('lapis_lazuli', 5, 5 + 2 * t, 12 + 4 * t), item('book', 4, 2, 5), item('amethyst_shard', 4, 4, 10), item('glowstone_dust', 3, 4, 10), item('redstone', 3, 6, 14),
                 item('blaze_powder', 2, 1, 4), item('ghast_tear', t, 1, 2), item('phantom_membrane', 1, 1, 3), item('echo_shard', t - 1 if t > 1 else 0, 1, 2), item('end_crystal', 1 if t > 3 else 0)),
            pool(1, potion('potion', 'long_night_vision', 2), potion('potion', 'long_invisibility', 1 + t), potion('potion', 'strong_swiftness', 2), potion('potion', 'long_slow_falling', 1 + t), nothing(3)), bottles(t)]


def riches(t):
    return [pool((3, 5), tag('c:ingots/iron', 6 - t, 3, 8 + t), tag('c:ingots/gold', 5, 3, 7 + 2 * t), tag('c:gems/emerald', 4, 2, 5 + 2 * t), tag('c:gems/diamond', 1 + 2 * t, 1, 2 + t),
                 item('raw_iron_block', 1, 1, 2), item('gold_block', t, 1, 2), item('emerald_block', t - 1 if t > 1 else 0)),
            pool(1, item('netherite_scrap', (0, 1, 3, 6, 9)[t], 1, 1 + t // 3), item('ancient_debris', 2 if t > 3 else 0), item('diamond_block', 1 if t > 2 else 0), nothing(14 - t)), bottles(t)]


def castellan(t):
    """Мастерская Кастелана: механизмы, медь, детали цитадели."""
    return [pool((4, 6), item('redstone', 5, 8, 16 + 4 * t), item('copper_ingot', 5, 8, 18 + 4 * t), tag('c:ingots/iron', 5, 4, 9 + 2 * t), item('piston', 3, 2, 5), item('observer', 2, 1, 4),
                 item('comparator', 2, 1, 4), item('hopper', 2, 1, 2), item('lightning_rod', 1, 1, 3), item('iron_block', t, 1, 2), item('crafter', 1), item('spyglass', 1)),
            pool((1, 2), item('moon_dark:citadel_lamp', 3, 2, 5), item('moon_dark:citadel_crystal', 3, 2, 5), item('moon_dark:citadel_core', 1), item('music_disc_creator', 1 if t > 1 else 0)),
            pool(1, tag('c:gems/diamond', 1 + 2 * t, 1, 2 + t), item('heavy_core', 1 if t > 2 else 0), nothing(8 - t)), bottles(t)]


def askadar(t):
    """Сокровищница Аскадара: золото драконов, звёздные осколки, трофеи охоты."""
    return [pool((4, 6), tag('c:ingots/gold', 6, 5, 12 + 3 * t), item('gold_block', 1 + t, 1, 2), item('raw_gold', 4, 4, 10), item('bone_block', 3, 2, 6), item('arrow', 4, 12, 28), item('lapis_lazuli', 4, 5, 14),
                 item('golden_apple', 1 + t, 1, 2), item('fire_charge', 2, 2, 6), item('name_tag', 1)),
            pool((1, 2), item('moon_dark:star_lamp', 3, 2, 5), item('moon_dark:star_crystal', 3, 2, 5), item('moon_dark:star_core', 1), item('firework_rocket', 2, 6, 16)),
            pool(1, item('dragon_breath', t, 1, 3), item('golden_horse_armor', 3), item('diamond_horse_armor', t), item('elytra', 1 if t > 3 else 0), nothing(8 - t)), bottles(t)]


def malkhor(t):
    """Обломки Малхора: обсидиан, осколки Пустоты, следы павших."""
    return [pool((4, 6), item('obsidian', 5, 4, 8 + 2 * t), item('crying_obsidian', 4, 2, 5 + t), item('amethyst_shard', 5, 5, 14), item('ender_pearl', 3, 1, 3 + t // 2), item('soul_lantern', 2, 1, 3),
                 item('chorus_fruit', 2, 3, 8), item('bone', 3, 4, 10), item('skeleton_skull', 1), item('ender_eye', t, 1, 2)),
            pool((1, 2), item('moon_dark:void_lamp', 3, 2, 5), item('moon_dark:void_crystal', 3, 2, 5), item('moon_dark:void_core', 1)),
            pool(1, item('echo_shard', 1 + t, 1, 1 + t // 2), item('shulker_shell', t - 1 if t > 1 else 0, 1, 2), item('wither_skeleton_skull', 1 if t > 2 else 0), nothing(8 - t)), bottles(t)]


if __name__ == '__main__':
    for t, stage in enumerate(STAGES):
        folder = OUT / stage
        shutil.rmtree(folder, ignore_errors=True)
        folder.mkdir(parents=True)
        for kind in (supplies, arms, arcane, riches, castellan, askadar, malkhor):
            table = {'type': 'minecraft:chest', 'pools': kind(t)}
            (folder / f'{kind.__name__}.json').write_text(json.dumps(table, ensure_ascii=False, indent=2) + '\n', encoding='utf8')
    print('таблиц:', len(STAGES) * 7)
