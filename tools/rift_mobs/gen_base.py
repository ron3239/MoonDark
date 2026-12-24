"""Общие функции моделей из castellan_mobs/gen.py: тот файл тоже называется gen, поэтому грузим его по пути."""
import importlib.util
import os
import sys

_dir = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "castellan_mobs")
sys.path.insert(0, _dir)
_spec = importlib.util.spec_from_file_location("castellan_gen", os.path.join(_dir, "gen.py"))
_m = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_m)
Bone, C, anim, check_uv, faces, geo_json, mirror, mp, pack = (_m.Bone, _m.C, _m.anim, _m.check_uv, _m.faces, _m.geo_json, _m.mirror, _m.mp, _m.pack)
