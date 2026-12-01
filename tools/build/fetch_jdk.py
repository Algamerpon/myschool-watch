"""Скачивание JDK 17 в build-env. Запускается из %TEMP%, т.к. shell-процессы
не могут писать в рабочую папку сессии."""
import os, sys, time, urllib.request

ENV = os.path.join(os.environ["TEMP"], "myschool-build")
CACHE = os.path.join(ENV, "cache")
os.makedirs(CACHE, exist_ok=True)

URL = "https://api.adoptium.net/v3/binary/latest/17/ga/windows/x64/jdk/hotspot/normal/eclipse"
DEST = os.path.join(CACHE, "jdk17.zip")


def download(url, dest, label):
    t0 = time.time()
    req = urllib.request.Request(url, headers={"User-Agent": "curl/8"})
    with urllib.request.urlopen(req, timeout=60) as r, open(dest, "wb") as f:
        total = int(r.headers.get("Content-Length") or 0)
        done = 0
        last = 0
        while True:
            chunk = r.read(1 << 20)
            if not chunk:
                break
            f.write(chunk)
            done += len(chunk)
            if done - last >= 40 * (1 << 20):
                last = done
                sp = done / max(time.time() - t0, 0.001) / (1 << 20)
                print(f"  {label}: {done/(1<<20):.0f}/{total/(1<<20):.0f} MB  {sp:.1f} MB/s", flush=True)
    sz = os.path.getsize(dest)
    print(f"{label}: {sz/(1<<20):.1f} MB за {time.time()-t0:.1f}s", flush=True)
    return sz


if __name__ == "__main__":
    if os.path.exists(DEST) and os.path.getsize(DEST) > 150 * (1 << 20):
        print(f"уже скачан: {DEST}")
    else:
        download(URL, DEST, "JDK 17")
