"""Скачивает русский язык для Tesseract, если его нет в проекте.

Файл `rus.traineddata` весит несколько мегабайт, поэтому в git его не кладём:
`.gitignore` его скрывает, а сборка подтягивает сама. Если файл уже на месте,
ничего не скачивается.
"""
import os
import sys
import urllib.request

PROJECT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
TARGET = os.path.join(PROJECT, "app", "src", "main", "assets", "tessdata", "rus.traineddata")
URLS = [
    "https://github.com/tesseract-ocr/tessdata_fast/raw/main/rus.traineddata",
    "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main/rus.traineddata",
]
MIN_SIZE = 500_000


def main():
    if os.path.exists(TARGET) and os.path.getsize(TARGET) >= MIN_SIZE:
        print("rus.traineddata уже на месте", flush=True)
        return 0

    os.makedirs(os.path.dirname(TARGET), exist_ok=True)
    temp = TARGET + ".part"
    last = None
    for url in URLS:
        try:
            print("скачиваю", url, flush=True)
            with urllib.request.urlopen(url, timeout=60) as response, open(temp, "wb") as out:
                out.write(response.read())
            if os.path.getsize(temp) >= MIN_SIZE:
                os.replace(temp, TARGET)
                print(f"готово: {TARGET} ({os.path.getsize(TARGET)/(1<<20):.1f} MB)", flush=True)
                return 0
            last = f"файл слишком маленький: {os.path.getsize(temp)} байт"
        except Exception as e:  # сеть может быть недоступна
            last = e
        if os.path.exists(temp):
            os.remove(temp)

    print("ВНИМАНИЕ: русский язык для распознавания фото не скачался.", flush=True)
    print("Причина:", last, flush=True)
    print("Приложение соберётся, но блок «Фото расписания» будет скрыт.", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
