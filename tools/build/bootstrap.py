"""Разворачивает тулчейн с нуля и собирает APK. Один вход для повторяемости.

    python tools/build/bootstrap.py

Шаги: JDK 17 -> Android cmdline-tools -> packages -> лицензии -> Gradle -> сборка.
Всё кладётся в %TEMP%/myschool-build, потому что песочница запрещает подпроцессам
писать в рабочую папку проекта.
"""
import os
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
ENV = os.path.join(os.environ["TEMP"], "myschool-build")
SDK = os.path.join(ENV, "sdk")
JDK_BASE = os.path.join(ENV, "jdk")

STEPS = [
    ("JDK 17", "fetch_jdk.py", None),
    ("Android tools + Gradle", "fetch_tools.py", ["all"]),
    ("лицензии SDK", "accept_licenses.py", None),
    ("пакеты SDK", "install_sdk.py", None),
    ("APK", "build_all.py", ["apk"]),
]


def jdk_present():
    if not os.path.isdir(JDK_BASE):
        return False
    return any(n.startswith("jdk-17") for n in os.listdir(JDK_BASE))


def main():
    print(f"build env: {ENV}", flush=True)
    for title, script, args in STEPS:
        if script == "fetch_jdk.py" and jdk_present():
            print(f"== {title}: уже есть", flush=True)
            continue
        cmd = [sys.executable, os.path.join(HERE, script)] + (args or [])
        print(f"\n== {title} ==", flush=True)
        rc = subprocess.call(cmd)
        if rc != 0:
            print(f"ШАГ УПАЛ: {title} (exit={rc})", flush=True)
            sys.exit(rc)
    print("\nготово. APK лежат в", os.path.join(ENV, "out"), flush=True)


if __name__ == "__main__":
    main()
