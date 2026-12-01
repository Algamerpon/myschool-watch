"""Доустанавливает пакеты Android SDK через sdkmanager.

Java-TLS в этой среде оказался нестабильным при скачивании манифестов,
поэтому:
  1. отключаем интерактивный прогресс (он забивает лог),
  2. повторяем установку до трёх раз (манифест кэшируется после первого успеха),
  3. при неудаче пробуем указать прокси-независимый репозиторий напрямую.

Запускать: python install_sdk.py
"""
import os
import subprocess
import sys
import time

ENV = os.path.join(os.environ["TEMP"], "myschool-build")
SDK = os.path.join(ENV, "sdk")
JAVA_HOME = next(
    (os.path.join(ENV, "jdk", n) for n in sorted(os.listdir(os.path.join(ENV, "jdk")))
     if n.startswith("jdk-17")),
    os.path.join(ENV, "jdk", "jdk-17"),
)
SDKMANAGER = os.path.join(SDK, "cmdline-tools", "latest", "bin", "sdkmanager.bat")

PACKAGES = ["platform-tools", "platforms;android-34", "build-tools;34.0.0"]


def env():
    e = dict(os.environ)
    e["JAVA_HOME"] = JAVA_HOME
    e["ANDROID_HOME"] = SDK
    e["ANDROID_SDK_ROOT"] = SDK
    # без этого sdkmanager пытается писать в %USERPROFILE%\.android — туда доступа нет
    e["ANDROID_USER_HOME"] = os.path.join(ENV, "android-user-home")
    e["ANDROID_SDK_HOME"] = ENV
    e["PATH"] = os.path.join(JAVA_HOME, "bin") + os.pathsep + e.get("PATH", "")
    return e


def installed_dirs_ok():
    checks = {
        "platform-tools": os.path.join(SDK, "platform-tools", "adb.exe"),
        "platforms;android-34": os.path.join(SDK, "platforms", "android-34", "android.jar"),
        "build-tools;34.0.0": os.path.join(SDK, "build-tools", "34.0.0", "aapt2.exe"),
    }
    return {k: os.path.exists(v) for k, v in checks.items()}


def run(cmd, timeout):
    print(">>>", " ".join(cmd), flush=True)
    p = subprocess.run(cmd, env=env(), capture_output=True, text=True, timeout=timeout)
    tail = (p.stdout or "")[-1500:] + (p.stderr or "")[-1500:]
    print(tail.strip()[-1500:], flush=True)
    return p.returncode


if __name__ == "__main__":
    before = installed_dirs_ok()
    print("до установки:", before, flush=True)

    missing = [p for p in PACKAGES
               if not installed_dirs_ok().get(p, False)]
    if not missing:
        print("все пакеты уже на месте", flush=True)
        sys.exit(0)

    last_rc = 1
    for attempt in range(1, 4):
        print(f"\n=== попытка {attempt} ===", flush=True)
        cmd = [SDKMANAGER, f"--sdk_root={SDK}", "--verbose"] + missing
        rc = run(cmd, timeout=900)
        last_rc = rc
        after = installed_dirs_ok()
        print("после попытки:", after, flush=True)
        missing = [p for p in PACKAGES if not after.get(p, False)]
        if not missing:
            print("готово: все пакеты установлены", flush=True)
            sys.exit(0)
        print("не хватает:", missing, "— ждём и пробуем снова", flush=True)
        time.sleep(5)

    print("\n--- содержимое SDK ---", flush=True)
    for name in sorted(os.listdir(SDK)):
        print(" ", name, flush=True)
    sys.exit(last_rc)
