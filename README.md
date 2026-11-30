# MoonDark: Королевский гамбит Пустоты

RPG-мод для Minecraft: игрок мечом «Чёрная Луна» взламывает мобов Пантеона и собирает Теневую Армию. Над основой растут данж 40-го дня, разломы, личное измерение и классы других Пантеонов.

Геймдизайн (геймкарта, лор, референсы, план работ) лежит отдельно от кода, в хранилище Obsidian `MoonDark docs/`.

## Платформа

| Что | Версия |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.234 (ModDevGradle 2.0.141) |
| Java | 21 (JDK, не JRE) |
| GeckoLib | 4.9.1 — модели, анимации, рендер сущностей |
| Curios | 9.x (через CurseMaven) — слот амулета |

## Сборка и запуск

Нужен JDK 21 (например, Eclipse Temurin 21). Если `JAVA_HOME` указывает на старую Java, Gradle не запустится.

```bash
./gradlew build              # собрать jar в build/libs
./gradlew runClient          # клиент, папка run/
./gradlew runServer          # выделенный сервер, папка run-server/
./gradlew runGameTestServer  # серверные GameTest, папка run-gametest/
```

Перед первым `runServer` прочитайте EULA Minecraft и, если согласны, поставьте `eula=true` в `run-server/eula.txt`.

## Проверки

- CI (GitHub Actions) собирает мод и запускает GameTest-сервер на каждый push и pull request.
- GameTest лежат в `com.moonDark.gametest`, шаблоны — в `data/moon_dark/structure/gametest/`.

## Конфиг

Балансные числа — в серверном конфиге `config/moon_dark-server.toml`. Для отдельного мира его можно переопределить файлом `<мир>/serverconfig/moon_dark-server.toml`.

## Модели

Правила создания моделей, анимаций и текстур GeckoLib — в [SPEC_FOR_AI.md](SPEC_FOR_AI.md).
