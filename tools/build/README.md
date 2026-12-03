# Скрипты сборки

Здесь лежит всё, что нужно, чтобы собрать APK из командной строки, без Android Studio.
Скрипты проверены: на них собраны `app-debug.apk` и `wear-debug.apk`.

## Зачем отдельная папка в `%TEMP%`

Песочница, в которой я собирал проект, запрещает подпроцессам (python, java, gradle)
писать в папку проекта — писать можно только в `%TEMP%`. Поэтому тулчейн и копия
проекта живут в `%TEMP%\myschool-build`, а готовые APK складываются в
`%TEMP%\myschool-build\out`.

У вас таких ограничений нет: можно собирать обычным `./gradlew` из Android Studio.

## Быстрый старт

```bash
python tools/build/bootstrap.py      # тулчейн + сборка, один раз
python tools/build/build_all.py apk  # пересборка APK
python tools/build/build_all.py test # только тесты парсера (быстро)
```

## Что делает каждый скрипт

| Скрипт | Назначение |
|---|---|
| `bootstrap.py` | полный цикл: JDK → SDK → лицензии → пакеты → сборка |
| `fetch_jdk.py` | скачивает JDK 17 (Temurin) в `%TEMP%` |
| `fetch_tools.py` | скачивает Android cmdline-tools и Gradle 8.7 |
| `accept_licenses.py` | пишет файлы лицензий SDK (`y \| sdkmanager` здесь не работает: подпроцесс не может читать stdin) |
| `install_sdk.py` | ставит `platform-tools`, `platforms;android-34`, `build-tools;34.0.0` |
| `build_all.py` | копирует проект в `%TEMP%`, пишет `local.properties`, запускает Gradle, складывает APK в `out/` |
| `fetch_tessdata.py` | скачивает русский язык Tesseract в `app/src/main/assets/tessdata` (в git его нет) |
| `debug_parser.py`, `trace_v2.py`, `trace_exact.py` | черновые отладочные скрипты, оставлены для истории; в сборке не участвуют |

## Важные грабли, которые уже обойдены

- **`ANDROID_USER_HOME`**: без него `sdkmanager` и Gradle лезут в `%USERPROFILE%\.android`,
  куда в песочнице доступа нет. Скрипты выставляют эту переменную в `%TEMP%`.
- **Сеть**: `curl` и PowerShell падают на TLS (`schannel: SEC_E_NO_CREDENTIALS`),
  а Python (OpenSSL) и Java (свой TLS-стек) ходят нормально. Поэтому скачивание — Python,
  а скачивание зависимостей — Gradle.
- **`gradle-daemon`** запускается одноразово (`--no-daemon`): в песочнице файловый watcher
  падает с `Couldn't open current thread`, поэтому сборка идёт без демона.
- **`rmtree` в Windows** может не удалить `build/` из-за занятых дескрипторов —
  `build_all.py` снимает атрибуты, повторяет попытки и при неудаче переименовывает папку.
