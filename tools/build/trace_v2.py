"""Точная трассировка с учётом Java-синтаксиса регулярных выражений.

Полностью повторяет порядок правил parseScreen из Kotlin, чтобы найти,
на какой линии урок теряется. Запускать: python trace_v2.py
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
# Java \p{L}\p{N} -> Python: буквы/цифры
HWTEXTSTART = re.compile(r"(?i)^(№|№\s*\d|упр\.?|упражнение|стр\.?|страница|пар\.?|параграф|задача|задачи|п\.\s*\d|\d+\s*[.)]\s*\d)")
SCHOOLNOISE = re.compile(r"(?i)(домашн|задани|оцен[кч]|балл|отметк|урок\s*\d|перемен|кабинет|каб\.|учител|посещаем|срок|до\s+\d)")

IGNORED = {"расписание", "дневник", "назад", "сегодня", "завтра", "неделя", "понедельник", "вторник",
           "среда", "четверг", "пятница", "суббота", "воскресенье", "оценки", "домашнее задание",
           "задания", "уроки", "меню", "профиль", "настройки", "моя школа", "главная", "уведомления",
           "сообщения", "урок", "перемена"}


def clean_subject(raw):
    s = LEADING.sub(" ", raw)
    m = ROOMRX.search(s)
    if m:
        s = s.replace(m.group(0), " ")
    m = TEACHERRX.search(s)
    if m:
        s = s.replace(m.group(0), " ")
    s = NOISE.sub(" ", s).strip().split("  ")[0].strip().strip("-–—:,. ")
    return s if sum(ch.isalpha() for ch in s) >= 2 else ""


def looks_like_subject(line):
    if len(line) < 2 or len(line) > 70:
        return False
    if line.lower().strip() in IGNORED:
        return False
    if TIMERANGE.search(line) or HWPREFIX.search(line):
        return False
    if SCHOOLNOISE.search(line):
        return False
    if HWTEXTSTART.search(line):
        return False
    return sum(ch.isalpha() for ch in line) >= 2


def join_text(a, b):
    return b if not a else (a if not b else a + "; " + b)


def parse_screen(raw, trace=False):
    lines = [re.sub(r"\s+", " ", l).strip() for l in raw.replace("\r", "\n").split("\n")]
    lines = [l for l in lines if l]
    lessons, pend_subj, pend_idx, hw_label = [], None, None, False

    def log(m):
        if trace:
            subs = [(l["index"], l["subject"], l["homework"]) for l in lessons]
            print(f"   {m:52} lessons={subs}")

    for line in lines:
        if HWLABEL.match(line):
            hw_label = True
            log(f"{line!r} -> ярлык ДЗ")
            continue
        m = INDEXONLY.match(line)
        if m:
            pend_idx = int(m.group(1))
            pend_subj = None
            log(f"{line!r} -> номер {pend_idx}")
            continue
        hw = HWANY.search(line)
        hw_text = hw.group(1).strip() if hw else ""
        line_wo = (line[:hw.start()] + line[hw.end():]).strip() if hw else line
        rest_quiet = (not line_wo) or (not looks_like_subject(line_wo))
        if hw and len(hw_text) >= 2 and lessons and rest_quiet:
            lessons[-1]["homework"] = join_text(lessons[-1]["homework"], hw_text)
            hw_label = False
            log(f"{line!r} -> ДЗ к {lessons[-1]['index']}: {hw_text!r}")
            continue
        t = TIMERANGE.search(line)
        if t:
            lead = LEADING.search(line)
            idx = int(lead.group(1)) if lead else (pend_idx if pend_idx else len(lessons) + 1)
            subj = clean_subject(line.replace(t.group(0), " ")) or (pend_subj or "")
            hwv = hw_text if (hw and len(hw_text) >= 2) else ""
            pend_subj = None
            pend_idx = None
            hw_label = False
            r = ROOMRX.search(line)
            lessons.append({"index": idx, "start": f"{int(t.group(1)):02d}:{t.group(2)}",
                            "end": f"{int(t.group(3)):02d}:{t.group(4)}", "subject": subj,
                            "room": r.group(1).strip() if r else "", "homework": hwv})
            log(f"{line!r} -> УРОК {idx} {subj!r}")
            continue
        if lessons:
            last = lessons[-1]
            r = ROOMRX.fullmatch(line)
            if r and not last["room"]:
                last["room"] = r.group(1).strip()
                log(f"{line!r} -> кабинет")
                continue
            tc = TEACHERRX.fullmatch(line)
            if tc and not last["teacher"]:
                last["teacher"] = tc.group(1).strip()
                log(f"{line!r} -> учитель")
                continue
        looks_hw = hw_label or (bool(lessons) and bool(lessons[-1]["subject"]) and bool(HWTEXTSTART.search(line)))
        if looks_hw:
            if hw and len(hw_text) >= 2:
                if lessons:
                    lessons[-1]["homework"] = join_text(lessons[-1]["homework"], hw_text)
                log(f"{line!r} -> ДЗ(5a) {hw_text!r}")
            elif lessons:
                lessons[-1]["homework"] = join_text(lessons[-1]["homework"], line)
                log(f"{line!r} -> ДЗ(5b) {line!r}")
            hw_label = False
            continue
        if looks_like_subject(line):
            if lessons and not lessons[-1]["subject"]:
                lessons[-1]["subject"] = line
                pend_idx = None
                log(f"{line!r} -> предмет к {lessons[-1]['index']}")
            else:
                pend_subj = line
                log(f"{line!r} -> предмет в ожидании")
            continue
        log(f"{line!r} -> пропущено")
    return sorted(lessons, key=lambda x: x["index"])


DUMP = """Расписание
Понедельник, 30 ноября
1.
Алгебра
08:30–09:15
каб. 12
Домашнее задание: № 345, стр. 78
2.
Русский язык
09:25–10:10
каб. 8
ДЗ: упр. 210
3.
Физика
10:25–11:10
каб. 21"""

print("=== ОСНОВНОЙ ДАМП ===")
res = parse_screen(DUMP, trace=True)
print("ИТОГ:", res)
print()
print("=== C: 'Алгебра — ДЗ: № 345' ===")
print("ИТОГ:", parse_screen("Алгебра — ДЗ: № 345", trace=True))
