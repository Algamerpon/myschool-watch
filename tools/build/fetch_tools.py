"""Скачивание Android command-line tools и Gradle в build-env."""
import os, sys, time, urllib.request

ENV = os.path.join(os.environ["TEMP"], "myschool-build")
CACHE = os.path.join(ENV, "cache")
os.makedirs(CACHE, exist_ok=True)

TOOLS = ("https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip",
         os.path.join(CACHE, "cmdline-tools.zip"))
GRADLE = ("https://services.gradle.org/distributions/gradle-8.7-bin.zip",
          os.path.join(CACHE, "gradle-8.7-bin.zip"))


def download(url, dest, label, min_size_mb=50):
    if os.path.exists(dest) and os.path.getsize(dest) > min_size_mb * (1 << 20):
        print(f"{label}: уже скачан ({os.path.getsize(dest)/(1<<20):.0f} MB)", flush=True)
        return
    t0 = time.time()
    req = urllib.request.Request(url, headers={"User-Agent": "curl/8"})
    part = dest + ".part"
    with urllib.request.urlopen(req, timeout=60) as r, open(part, "wb") as f:
        total = int(r.headers.get("Content-Length") or 0)
        done = 0
        while True:
            chunk = r.read(1 << 20)
            if not chunk:
                break
            f.write(chunk)
            done += len(chunk)
            if done % (100 << 20) < (1 << 20):
                print(f"  {label}: {done/(1<<20):.0f}/{total/(1<<20):.0f} MB", flush=True)
    os.replace(part, dest)
    print(f"{label}: {os.path.getsize(dest)/(1<<20):.1f} MB за {time.time()-t0:.1f}s", flush=True)


if __name__ == "__main__":
    target = sys.argv[1] if len(sys.argv) > 1 else "all"
    jobs = {"tools": TOOLS, "gradle": GRADLE}
    for name, (url, dest) in jobs.items():
        if target in ("all", name):
            download(url, dest, name)
