"""
Все комнаты разломов: python tools/rift_rooms/build.py [корень ресурсов].

Пишет чертежи в data/moon_dark/structure/rift/<тема>/ и пулы сборки. После этого комнаты пропускаются
через Конструктор структур в самой игре (проверка riftRoomsThroughConstructor): каждая ставится в мир,
сохраняется Конструктором, и его файл заменяет чертёж — см. import_constructor.py. Любую комнату можно
открыть и править Конструктором по имени «moon_dark:rift/<тема>/<комната>».
"""
import sys

import askadar
import castellan
import malkhor

if __name__ == "__main__":
    root = sys.argv[1] if len(sys.argv) > 1 else "src/main/resources"
    for theme in (castellan, askadar, malkhor):
        theme.main(root)
