"""Диагностический APK: в нём служба чтения экрана пишет трассировку каждого
решения парсера в logcat. Нужен, чтобы увидеть, как именно из экрана «Моей школы»
получаются 13 уроков. Модуль shared при этом не меняется — собирается отдельная
копия проекта с патчем.
"""
import os
import re
import shutil
import sys

ENV = os.path.join(os.environ["TEMP"], "myschool-build")
BUILD = os.path.join(ENV, "build")
SRC = os.path.join(BUILD, "project")          # обычная копия, уже собранная
DBG = os.path.join(BUILD, "project-diag")
JDK_BASE = os.path.join(ENV, "jdk")
JDK = next(os.path.join(JDK_BASE, n) for n in sorted(os.listdir(JDK_BASE)) if n.startswith("jdk-17"))
SDK = os.path.join(ENV, "sdk")
GRADLE = os.path.join(ENV, "gradle-raw", "gradle-8.7", "bin", "gradle.bat")
GRADLE_HOME = os.path.join(ENV, "gradle-home")

SERVICE = "app/src/main/kotlin/ru/mojashkola/watch/collect/JournalAccessibilityService.kt"


def env():
    e = dict(os.environ)
    e["JAVA_HOME"] = JDK
    e["ANDROID_HOME"] = SDK
    e["ANDROID_SDK_ROOT"] = SDK
    e["ANDROID_USER_HOME"] = os.path.join(ENV, "android-user-home")
    e["GRADLE_USER_HOME"] = GRADLE_HOME
    e["PATH"] = os.path.join(JDK, "bin") + os.pathsep + e.get("PATH", "")
    return e


def copy_project():
    for d in (DBG,):
        if os.path.isdir(d):
            shutil.rmtree(d, ignore_errors=True)
    shutil.copytree(SRC, DBG, ignore=shutil.ignore_patterns("build", ".gradle"))
    shutil.copy2(os.path.join(SRC, "local.properties"), os.path.join(DBG, "local.properties"))

    path = os.path.join(DBG, SERVICE)
    src = open(path, encoding="utf-8").read()
    hook = (
        "        Diagnostics.save(this, pkg, text)\n"
        "        ru.mojashkola.watch.collect.DiagTrace.trace(this, pkg, text)\n"
    )
    if "DiagTrace" not in src:
        src = src.replace("        Diagnostics.save(this, pkg, text)\n", hook, 1)
    open(path, "w", encoding="utf-8").write(src)

    trace_file = os.path.join(DBG, "app/src/main/kotlin/ru/mojashkola/watch/collect/DiagTrace.kt")
    os.makedirs(os.path.dirname(trace_file), exist_ok=True)
    with open(trace_file, "w", encoding="utf-8") as f:
        f.write(TRACE_KT)
    print("патч применён:", SERVICE, "+ DiagTrace.kt", flush=True)


TRACE_KT = r'''package ru.mojashkola.watch.collect

import android.content.Context
import android.util.Log
import ru.mojashkola.watch.shared.parse.JournalParser

/**
 * Отладочная трассировка парсера. Пишет в logcat (тег SchoolDiag) не только
 * итог, но и сырые строки с их длиной и первые элементы. Удаляется после калибровки.
 */
object DiagTrace {

    private const val TAG = "SchoolDiag"

    fun trace(context: Context, pkg: String, raw: String) {
        runCatching {
            val day = JournalParser.parseScreen(raw, "2026-01-01")
            Log.i(TAG, "=== SCREEN pkg=$pkg chars=${raw.length} ===")

            val lines = raw.split('\n', '\r').map { it.trim() }.filter { it.isNotEmpty() }
            Log.i(TAG, "lines=${lines.size}")
            lines.take(80).forEachIndexed { i, l ->
                Log.i(TAG, "L${i} | ${l.take(110)}")
            }

            Log.i(TAG, "=== PARSED ${day.lessons.size} lessons ===")
            day.lessons.forEach { l ->
                Log.i(TAG, "P | idx=${l.index} | ${l.start}-${l.end} | ${l.subject} | каб=${l.room} | ДЗ=${l.homework.take(60)}")
            }
        }.onFailure { Log.e(TAG, "trace failed", it) }
    }
}
'''


def run_gradle(tasks, timeout=3600):
    cmd = [GRADLE, "--project-dir", DBG, "--no-daemon", "--console=plain",
           "-Dorg.gradle.jvmargs=-Xmx3g -Dfile.encoding=UTF-8"] + tasks
    import subprocess
    print(">>>", " ".join(tasks), flush=True)
    p = subprocess.run(cmd, env=env(), capture_output=True, text=True,
                       encoding="utf-8", errors="replace", timeout=timeout)
    out = (p.stdout or "") + "\n" + (p.stderr or "")
    log = os.path.join(BUILD, "gradle-diag.log")
    open(log, "w", encoding="utf-8").write(out)
    print(out[-4000:], flush=True)
    print("лог:", log, flush=True)
    return p.returncode


if __name__ == "__main__":
    copy_project()
    rc = run_gradle([":app:assembleDebug"])
    if rc != 0:
        sys.exit(rc)
    apk = os.path.join(DBG, "app", "build", "outputs", "apk", "debug", "app-debug.apk")
    dst = os.path.join(ENV, "out", "app-diag.apk")
    shutil.copy2(apk, dst)
    print("готово:", dst, f"{os.path.getsize(dst)/(1<<20):.1f} MB", flush=True)
