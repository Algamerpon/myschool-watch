"""Собирает проект: подтягивает его в %TEMP% (туда shell-процессам можно писать),
настраивает Gradle под локальный SDK/JDK и запускает нужные задачи.

Режимы:
  python build_all.py test     — только юнит-тесты парсера (быстрая проверка)
  python build_all.py apk      — тесты + debug APK телефона и часов
  python build_all.py release  — тесты + release APK телефона и часов
"""
import os
import shutil
import subprocess
import sys
import time

WORKSPACE_PROJECT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
ENV = os.path.join(os.environ["TEMP"], "myschool-build")
BUILD = os.path.join(ENV, "build")
SDK = os.path.join(ENV, "sdk")
GRADLE = os.path.join(ENV, "gradle-raw", "gradle-8.7", "bin", "gradle.bat")
GRADLE_HOME = os.path.join(ENV, "gradle-home")
COPY = os.path.join(BUILD, "project")


def find_jdk():
    base = os.path.join(ENV, "jdk")
    if os.path.isdir(base):
        for name in sorted(os.listdir(base)):
            if name.startswith("jdk-17"):
                return os.path.join(base, name)
    raise SystemExit("JDK 17 не найден. Запустите python tools/build/bootstrap.py")


JDK = find_jdk()

SKIP_DIRS = {"build", ".gradle", ".git"}


def force_rmtree(path):
    """Windows может держать дескрипторы на файлах в build/ — снимаем read-only и повторяем."""
    if not os.path.isdir(path):
        return
    for root, dirs, files in os.walk(path):
        for name in dirs + files:
            try:
                os.chmod(os.path.join(root, name), 0o777)
            except OSError:
                pass
    last = None
    for attempt in range(5):
        try:
            shutil.rmtree(path)
            return
        except OSError as e:
            last = e
            time.sleep(1.5)
    # если совсем не удаляется — переименуем и продолжим, старый мусор не мешает
    trash = path + f"-old-{int(time.time())}"
    try:
        os.replace(path, trash)
        print(f"не удалось удалить {path} ({last}); переименовано в {trash}", flush=True)
    except OSError:
        raise last


def ensure_tessdata():
    """Русский язык для Tesseract весит мегабайты и в git не лежит."""
    sys.path.insert(0, os.path.join(WORKSPACE_PROJECT, "tools", "build"))
    import fetch_tessdata
    fetch_tessdata.main()


def sync_sources():
    force_rmtree(COPY)
    # Копируем только исходники, без мусора из прошлых отладок.
    shutil.copytree(WORKSPACE_PROJECT, COPY, ignore=shutil.ignore_patterns(
        *SKIP_DIRS, "*.NEW.kt", "*.pending.kt", "DiagTest.kt", "diag_*", "_diag*"
    ))
    count = sum(len(f) for _, _, f in os.walk(COPY))
    print(f"скопировано файлов: {count} -> {COPY}", flush=True)


def write_local_properties():
    path = os.path.join(COPY, "local.properties")
    with open(path, "w", encoding="utf-8") as f:
        f.write(f"sdk.dir={SDK.replace(chr(92), '/')}\n")
    print("local.properties: sdk.dir=" + SDK.replace(chr(92), "/"), flush=True)


def make_env():
    e = dict(os.environ)
    e["JAVA_HOME"] = JDK
    e["ANDROID_HOME"] = SDK
    e["ANDROID_SDK_ROOT"] = SDK
    e["ANDROID_USER_HOME"] = os.path.join(ENV, "android-user-home")
    e["GRADLE_USER_HOME"] = GRADLE_HOME
    e["PATH"] = os.path.join(JDK, "bin") + os.pathsep + e.get("PATH", "")
    return e


def run_gradle(tasks, timeout=2400):
    cmd = [
        GRADLE,
        "--project-dir", COPY,
        "--no-daemon",
        "--console=plain",
        # Раньше здесь стоял build cache, и тесты «проходили» из кэша, даже когда
        # исходники изменились. Для тестов кэш опасен: он прячет реальные падения.
        "--no-build-cache",
        "-Dorg.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8",
    ] + tasks
    print(">>>", " ".join(tasks), flush=True)
    t0 = time.time()
    p = subprocess.run(cmd, env=make_env(), capture_output=True, text=True,
                       encoding="utf-8", errors="replace", timeout=timeout)
    out = (p.stdout or "") + "\n" + (p.stderr or "")
    os.makedirs(BUILD, exist_ok=True)
    log = os.path.join(BUILD, "gradle.log")
    with open(log, "w", encoding="utf-8") as f:
        f.write(out)
    print(f"--- лог, последние 7000 символов ({time.time()-t0:.0f}s, exit={p.returncode}) ---", flush=True)
    print(out[-7000:], flush=True)
    print(f"полный лог: {log}", flush=True)
    return p.returncode


APK_SOURCES = {
    "app-debug.apk": os.path.join(COPY, "app", "build", "outputs", "apk", "debug", "app-debug.apk"),
    "wear-debug.apk": os.path.join(COPY, "wear", "build", "outputs", "apk", "debug", "wear-debug.apk"),
}
RELEASE_APK_SOURCES = {
    "app-release.apk": os.path.join(COPY, "app", "build", "outputs", "apk", "release", "app-release.apk"),
    "wear-release.apk": os.path.join(COPY, "wear", "build", "outputs", "apk", "release", "wear-release.apk"),
}
OUT = os.path.join(ENV, "out")


def collect_apks(sources):
    """Копирует готовые APK в ENV/out — эта папка не пересоздаётся при синхронизации."""
    os.makedirs(OUT, exist_ok=True)
    found = []
    for name, src in sources.items():
        if os.path.exists(src):
            dst = os.path.join(OUT, name)
            shutil.copy2(src, dst)
            found.append((dst, os.path.getsize(dst)))
    for path, size in found:
        print(f"APK: {path}  ({size/(1<<20):.1f} MB)", flush=True)
    missing = [n for n in sources if n not in {os.path.basename(p) for p, _ in found}]
    for name in missing:
        print(f"ВНИМАНИЕ: {name} не найден — задача упала, старый файл в out/ не обновлён", flush=True)
    return found


if __name__ == "__main__":
    os.makedirs(BUILD, exist_ok=True)
    mode = sys.argv[1] if len(sys.argv) > 1 else "test"
    if mode == "version":
        sys.exit(run_gradle(["--version"], timeout=600))
    if mode == "test":
        sync_sources()
        write_local_properties()
        sys.exit(run_gradle([":shared:testDebugUnitTest"], timeout=2400))
    if mode == "apk":
        ensure_tessdata()
        sync_sources()
        write_local_properties()
        rc = run_gradle([":shared:testDebugUnitTest", ":app:assembleDebug", ":wear:assembleDebug"],
                        timeout=3600)
        if rc == 0:
            collect_apks(APK_SOURCES)
        sys.exit(rc)
    if mode == "release":
        ensure_tessdata()
        sync_sources()
        write_local_properties()
        rc = run_gradle([":shared:testDebugUnitTest", ":app:assembleRelease", ":wear:assembleRelease"],
                        timeout=3600)
        if rc == 0:
            collect_apks(RELEASE_APK_SOURCES)
        sys.exit(rc)
    print("неизвестный режим:", mode)
    sys.exit(2)
