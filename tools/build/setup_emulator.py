"""Ставит систему эмулятора и AVD в %TEMP% (индекс android-34 нативные libs требует
пробелов в пути => берём android-33, он надёжнее).

Запуск: python setup_emulator.py
"""
import os
import subprocess
import sys

ENV = os.path.join(os.environ["TEMP"], "myschool-build")
SDK = os.path.join(ENV, "sdk")
JDK_BASE = os.path.join(ENV, "jdk")
JDK = next(os.path.join(JDK_BASE, n) for n in sorted(os.listdir(JDK_BASE)) if n.startswith("jdk-17"))
SDKMANAGER = os.path.join(SDK, "cmdline-tools", "latest", "bin", "sdkmanager.bat")
AVDMANAGER = os.path.join(SDK, "cmdline-tools", "latest", "bin", "avdmanager.bat")

PACKAGES = [
    "emulator",
    "system-images;android-33;google_apis;x86_64",
]
AVD_NAME = "myschool_test"


def env():
    e = dict(os.environ)
    e["JAVA_HOME"] = JDK
    e["ANDROID_HOME"] = SDK
    e["ANDROID_SDK_ROOT"] = SDK
    e["ANDROID_USER_HOME"] = os.path.join(ENV, "android-user-home")
    e["ANDROID_AVD_HOME"] = os.path.join(ENV, "avd")
    e["PATH"] = os.path.join(JDK, "bin") + os.pathsep + e.get("PATH", "")
    return e


def run(cmd, timeout=3600):
    print(">>>", " ".join(cmd), flush=True)
    p = subprocess.run(cmd, env=env(), capture_output=True, text=True,
                       encoding="utf-8", errors="replace", timeout=timeout)
    out = ((p.stdout or "") + (p.stderr or ""))[-3000:]
    print(out, flush=True)
    return p.returncode


if __name__ == "__main__":
    os.makedirs(os.path.join(ENV, "avd"), exist_ok=True)
    rc = run([SDKMANAGER, f"--sdk_root={SDK}"] + PACKAGES)
    if rc != 0:
        print("установка пакетов эмулятора упала", flush=True)
        sys.exit(rc)

    avd_dir = os.path.join(ENV, "avd")
    existing = os.listdir(avd_dir)
    if any(n.startswith(AVD_NAME) for n in existing):
        print("AVD уже существует:", [n for n in existing if n.startswith(AVD_NAME)], flush=True)
        sys.exit(0)

    # avdmanager спрашивает «Create AVD? [no]» — отвечаем через stdin-файл,
    # т.к. пайпы в этом окружении недоступны.
    answer_file = os.path.join(ENV, "avd_answer.txt")
    with open(answer_file, "w", encoding="utf-8") as f:
        f.write("no\n")
    with open(answer_file, "rb") as stdin_file:
        cmd = [AVDMANAGER, "create", "avd", "-n", AVD_NAME, "-k",
               "system-images;android-33;google_apis;x86_64", "-d", "pixel_5", "--force"]
        print(">>>", " ".join(cmd), flush=True)
        p = subprocess.run(cmd, env=env(), stdin=stdin_file, capture_output=True,
                           text=True, encoding="utf-8", errors="replace", timeout=600)
        print((p.stdout or "")[-2000:], (p.stderr or "")[-2000:], flush=True)
    print("AVD_HOME:", avd_dir, "содержимое:", os.listdir(avd_dir), flush=True)
