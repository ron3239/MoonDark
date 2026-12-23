"""
Забрать комнаты, сохранённые Конструктором структур: python tools/rift_rooms/import_constructor.py [корень ресурсов].

Порядок: build.py пишет чертежи → `./gradlew runGameTestServer` ставит каждую комнату в мир и сохраняет
Конструктором (проверка riftRoomsThroughConstructor сверяет их блок в блок) → этот скрипт кладёт файлы
Конструктора в ресурсы мода. Комната старше своего чертежа не берётся.
"""
import os
import shutil
import sys

SAVED = "run-gametest/world/generated/moon_dark/structures/rift_constructor"

if __name__ == "__main__":
    root = sys.argv[1] if len(sys.argv) > 1 else "src/main/resources"
    target = os.path.join(root, "data", "moon_dark", "structure", "rift")
    taken = 0
    for theme in sorted(os.listdir(target)):
        for name in sorted(os.listdir(os.path.join(target, theme))):
            src, dst = os.path.join(SAVED, theme, name), os.path.join(target, theme, name)
            if not os.path.exists(src) or os.path.getmtime(src) < os.path.getmtime(dst):
                sys.exit(f"Комната {theme}/{name} не пропущена через Конструктор после последней правки — запустите runGameTestServer")
            shutil.copyfile(src, dst)
            taken += 1
    print(f"Комнат от Конструктора: {taken}")
