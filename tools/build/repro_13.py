"""Проверка гипотезы, откуда берутся 13 уроков вместо 7.

Воспроизводит текущую логику parseScreen (Kotlin) в двух вариантах
вёрстки дампа: «номер отдельным узлом» и «номер+время+предмет в одной строке».
Печатает результат, чтобы увидеть точку, где возникают лишние уроки.
"""
import re

TIMERANGE = re.compile(r"(\d{1,2})[:.](\d{2})\s*[–\-—−]\s*(\d{1,2})[:.](\d{2})")
ROOMRX = re.compile(r"(?i)(?:каб\.?|кабинет|ауд\.?|класс)\s*([0-9]{1,3}\s?[а-яёa-z]?)")
LEADING = re.compile(r"^\s*(\d{1,2})\s*[.)]\s*")
HWPREFIX = re.compile(r"(?i)^(домашнее\s+задание|домашка|дз|задание\s+на\s+дом)\s*[:\-–—]?\s*(.*)$")
TEACHERRX = re.compile(r"(?i)(?:учитель|преподаватель)\s*[:\-–—]?\s*(.+)")
NOISE = re.compile(r"[\s,;|•·»«\"']+")
INDEXONLY = re.compile(r"^\s*(\d{1,2})\s*[.)]?\s*$")
HWLABEL = re.compile(r"(?i)^(домашнее\s+задание|домашняя\s+работа|задание\s+на\s+дом|домашка|дз)\s*[:\-–—]?\s*$")
HWANY = re.compile(r"(?i)(?:домашнее\s+задание|домашняя\s+работа|домашка|(?:^|[\s|:;(])дз)\s*[:\-–—]?\s*(.+)$")
HWTEXTSTART = re.compile(r"(?i)^(№|№\s*\d|упр\.?|упражнение|стр\.?|страница|пар\.?|параграф|задача|задачи|п\.\s*\d|\d+\s*[.)]\s*\d)")
SCHOOLNOISE = re.compile(r"(?i)(домашн|задани|оцен[кч]|балл|отметк|урок\s*\d|перемен|кабинет|каб\.|учител|посещаем|срок|до\s+\d)")

IGNORED = {"расписание", "дневник", "назад", "сегодня", "завтра", "неделя", "понедельник", "вторник",
           "среда", "четверг", "пятница", "суббота", "воскресенье", "оценки", "домашнее задание",
           "задания", "уроки", "меню", "профиль", "настройки", "моя школа", "главная", "уведомления",
           "сообщения", "урок", "перемена"}


def clean_subject(raw):
    s = LEADING.sub(" ", raw)
    for rx in (ROOMRX, TEACHERRX):
        m = rx.search(s)
        if m:
            s = s.replace(m.group(0), " ")
    return NOISE.sub(" ", s).strip().split("  ")[0].strip().strip("-–—:,. ")


def looks_like_subject(line):
    if len(line) < 2 or len(line) > 70 or line.lower().strip() in IGNORED:
        return False
    if TIMERANGE.search(line) or HWPREFIX.search(line):
        return False
    if SCHOOLNOISE.search(line) or HWTEXTSTART.search(line):
        return False
    return sum(ch.isalpha() for ch in line) >= 2


def is_time_only(s):
    m = TIMERANGE.search(s)
    if not m:
        return False
    return sum(ch.isalnum() for ch in s[:m.start()] + s[m.end():]) == 0


def dedupe(lessons):
    out = []
    for l in lessons:
        same = [i for i, x in enumerate(out)
                if x["start"] and x["start"] == l["start"] and x["end"] == l["end"]
                and (x["subject"] == l["subject"] or not x["subject"] or not l["subject"])]
        if not same:
            out.append(l)
            continue
        x = out[same[0]]
        x["room"] = x["room"] or l["room"]
        x["homework"] = x["homework"] or l["homework"]
    return out


def parse(raw, dedupe_step=True):
    lines = [re.sub(r"\s+", " ", l).strip() for l in raw.replace("\r", "\n").split("\n")]
    lines = [l for l in lines if l]
    # dedupeAdjacent
    tmp = []
    for l in lines:
        if not tmp or tmp[-1] != l:
            tmp.append(l)
    lines = tmp
    # dropWholeBlockDuplicates
    n = len(lines)
    if n % 2 == 0 and lines[:n // 2] == lines[n // 2:]:
        lines = lines[n // 2:]

    lessons, pend_subj, pend_idx, pend_hw, hw_label = [], None, None, None, False
    last, open_container = None, False

    for line in lines:
        if HWLABEL.match(line):
            hw_label = True
            continue
        m = INDEXONLY.match(line)
        if m:
            pend_idx, pend_subj = int(m.group(1)), None
            continue
        hw = HWANY.search(line)
        hw_text = hw.group(1).strip() if hw else ""
        line_wo = (line[:hw.start()] + line[hw.end():]).strip() if hw else line
        rest_quiet = not line_wo or not looks_like_subject(line_wo)
        if hw and len(hw_text) >= 2 and lessons and rest_quiet:
            lastl = lessons.pop()
            if not open_container and lastl["homework"]:
                lessons.append(lastl)
            else:
                lastl["homework"] = (lastl["homework"] + "; " + hw_text) if lastl["homework"] else hw_text
                lessons.append(lastl)
            hw_label, open_container, last = False, False, lessons[-1]
            continue
        if hw and len(hw_text) >= 2 and looks_like_subject(line_wo):
            subj = clean_subject(line_wo)
            if last is not None and not last["subject"]:
                last["subject"] = subj
                last["homework"] = (last["homework"] + "; " + hw_text) if last["homework"] else hw_text
            else:
                pend_subj, pend_hw = subj, hw_text
            hw_label = False
            continue
        t = TIMERANGE.search(line)
        if t:
            if open_container and last is not None and is_time_only(line):
                continue
            start = f"{int(t.group(1)):02d}:{t.group(2)}"
            end = f"{int(t.group(3)):02d}:{t.group(4)}"
            lead = LEADING.search(line)
            idx = int(lead.group(1)) if lead else (pend_idx if pend_idx is not None else len(lessons) + 1)
            subj = clean_subject(line.replace(t.group(0), " ")) or (pend_subj or "")
            hwv = hw_text if (hw and len(hw_text) >= 2) else (pend_hw or "")
            pend_subj = pend_idx = pend_hw = None
            hw_label = False
            r = ROOMRX.search(line)
            lessons.append({"index": idx, "start": start, "end": end, "subject": subj,
                            "room": r.group(1).strip() if r else "", "homework": hwv})
            last = lessons[-1]
            open_container = bool(start and end and subj)
            continue
        if last is not None:
            r = ROOMRX.fullmatch(line)
            if r and not last["room"]:
                last["room"] = r.group(1).strip()
                continue
            tc = TEACHERRX.fullmatch(line)
            if tc and not last["teacher"] if "teacher" in last else False:
                continue
        looks_hw = hw_label or (last is not None and last["subject"] and HWTEXTSTART.search(line))
        if looks_hw:
            if last is not None:
                text = hw_text if (hw and len(hw_text) >= 2) else line
                dup = (not open_container) and bool(last["homework"])
                if not dup:
                    last["homework"] = (last["homework"] + "; " + text) if last["homework"] else text
            hw_label = False
            continue
        if looks_like_subject(line):
            if last is not None and not last["subject"]:
                last["subject"] = line
                if pend_hw:
                    last["homework"] = (last["homework"] + "; " + pend_hw) if last["homework"] else pend_hw
                pend_idx = pend_hw = None
            else:
                pend_subj = line
                open_container = False

    return dedupe(lessons) if dedupe_step else lessons


# Вариант А: как в тесте — номер отдельным узлом.
A = """Среда, 2 декабря
1.
Алгебра
08:30–09:15
каб. 12
Домашнее задание: № 345
2.
Физика
09:25–10:10
каб. 21
3.
История
10:25–11:10
каб. 5
ДЗ: параграф 4
4.
Биология
11:25–12:10
каб. 7
5.
Русский язык
12:25–13:10
каб. 8
6.
Английский язык
13:25–14:10
каб. 15
7.
Физкультура
14:25–15:10
спортзал"""

# Вариант Б: номер и время в одной строке, предмет следующей строкой (частая вёрстка).
B = """Среда, 2 декабря
1. 08:30–09:15
Алгебра
каб. 12
ДЗ: № 345
2. 09:25–10:10
Физика
каб. 21
3. 10:25–11:10
История
каб. 5
ДЗ: параграф 4
4. 11:25–12:10
Биология
каб. 7
5. 12:25–13:10
Русский язык
каб. 8
6. 13:25–14:10
Английский язык
каб. 15
7. 14:25–15:10
Физкультура
спортзал"""

for name, dump in (("A: номер отдельным узлом", A), ("B: номер+время в строке", B)):
    for dd in (True, False):
        res = parse(dump, dedupe_step=dd)
        print(f"\n=== {name} | dedupe={'on' if dd else 'off'} -> {len(res)} уроков ===")
        for l in res:
            print(f"  {l['index']:>2} | {l['subject'][:22]:22} | {l['start']}-{l['end']} | каб {l['room']:8} | {l['homework'][:24]}")
