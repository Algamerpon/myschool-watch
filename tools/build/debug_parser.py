"""Агент парсера для точной отладки: та же логика, что в JournalParser.kt,
но с трассировкой каждого решения по каждой строке."""
import re

system = """import re

TIMERANGE = re.compile(r"(\\d{1,2})[:.](\\d{2})\\s*[–\\-—−]\\s*(\\d{1,2})[:.](\\d{2})")
ROOMRX = re.compile(r"(?i)(?:каб\\.?|кабинет|ауд\\.?|класс)\\s*([0-9]{1,3}\\s?[а-яёa-z]?)")
LEADING = re.compile(r"^\\s*(\\d{1,2})\\s*[.)]\\s*")
HWPREFIX = re.compile(r"(?i)^(домашнее\\s+задание|домашка|дз|задание\\s+на\\s+дом)\\s*[:\\-–—]?\\s*(.*)$")
TEACHERRX = re.compile(r"(?i)(?:учитель|преподаватель)\\s*[:\\-–—]?\\s*(.+)")
NOISE = re.compile(r\"[\\s,;|•·»«\\\"']+\")
INDEXONLY = re.compile(r"^\\s*(\\d{1,2})\\s*[.)]?\\s*$")
HWANY = re.compile(r"(?i)(?:домашнее\\s+задание|домашка|(?:^|[\\s|:;(])дз)\\s*[:\\-–—]?\\s*(.+)$")

IGNORED = {"расписание","дневник","назад","сегодня","завтра","неделя","понедельник","вторник",
"среда","четверг","пятница","суббота","воскресенье","оценки","домашнее задание","задания","уроки",
"меню","профиль","настройки","моя школа","главная","уведомления","сообщения","урок","перемена"}

def clean_subject(raw):
    s = LEADING.sub(" ", raw)
    m = ROOMRX.search(s)
    if m: s = s.replace(m.group(0), " ")
    m = TEACHERRX.search(s)
    if m: s = s.replace(m.group(0), " ")
    s = NOISE.sub(" ", s).strip()
    s = s.split("  ")[0].strip()
    s = s.strip("-–—:,. ")
    return s if sum(ch.isalpha() for ch in s) >= 2 else ""

def looks_like_subject(line):
    if len(line) < 2 or len(line) > 70: return False
    if line.lower().strip() in IGNORED: return False
    if TIMERANGE.search(line): return False
    if HWPREFIX.search(line): return False
    return sum(ch.isalpha() for ch in line) >= 2

def join_text(a, b):
    if not a: return b
    if not b: return a
    return a + "; " + b

def parse_screen(raw, trace=False):
    lines = [re.sub(r"\\s+", " ", l).strip() for l in raw.replace("\\r", "\\n").split("\\n")]
    lines = [l for l in lines if l]
    lessons = []
    pending_subject = None
    pending_index = None
    for line in lines:
        def log(msg):
            if trace: print(f"   [{line[:38]:38}] {msg}")
        m = INDEXONLY.match(line)
        if m:
            pending_index = int(m.group(1)); pending_subject = None
            log(f"-> номер урока {pending_index}")
            continue
        hw = HWANY.search(line)
        hw_text = hw.group(1).strip() if hw else ""
        line_wo = (line[:hw.start()] + line[hw.end():]).strip() if hw else line
        rest_quiet = (not line_wo) or line_wo == (HWPREFIX.search(line).group(1).strip() if HWPREFIX.search(line) else "") or (not looks_like_subject(line_wo))
        if hw and len(hw_text) >= 2 and lessons and rest_quiet:
            lessons[-1]["homework"] = join_text(lessons[-1]["homework"], hw_text)
            log(f"-> ДЗ к уроку {lessons[-1]['index']}: {hw_text!r}")
            continue
        t = TIMERANGE.search(line)
        if t:
            start = "%02d:%02d" % (int(t.group(1)), int(t.group(2)))
            end = "%02d:%02d" % (int(t.group(3)), int(t.group(4)))
            lead = LEADING.search(line)
            idx = int(lead.group(1)) if lead else (pending_index if pending_index else len(lessons)+1)
            subj = clean_subject(line.replace(t.group(0), " ")) or (pending_subject or "")
            homework = hw_text if (hw and len(hw_text) >= 2) else ""
            pending_subject = None; pending_index = None
            r = ROOMRX.search(line)
            lessons.append({"index":idx,"start":start,"end":end,"subject":subj,"room":r.group(1).strip() if r else "","teacher":"","homework":homework})
            log(f"-> УРОК {idx} {start}-{end} subj={subj!r}")
            continue
        if lessons:
            last = lessons[-1]
            r = ROOMRX.fullmatch(line)
            if r and not last["room"]:
                last["room"] = r.group(1).strip(); log(f"-> кабинет {last['room']!r}"); continue
            tc = TEACHERRX.fullmatch(line)
            if tc and not last["teacher"]:
                last["teacher"] = tc.group(1).strip(); log(f"-> учитель {last['teacher']!r}"); continue
        if hw and len(hw_text) >= 2:
            if lessons:
                lessons[-1]["homework"] = join_text(lessons[-1]["homework"], hw_text)
                log(f"-> ДЗ (п.5) к уроку {lessons[-1]['index']}: {hw_text!r}")
            continue
        if looks_like_subject(line):
            if lessons and not lessons[-1]["subject"]:
                lessons[-1]["subject"] = line
                log(f"-> предмет для урока {lessons[-1]['index']}: {line!r}")
            else:
                pending_subject = line
                log(f"-> предмет в ожидании: {line!r}")
            continue
        log("-> пропущено")
    return sorted(lessons, key=lambda x: x["index"])
"""

exec(system)

cases = {
    "A. основной дамп": """Расписание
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
каб. 21""",
    "B. предмет, время, ДЗ отдельно": """Алгебра
08:30–09:15
каб. 12
Домашнее задание
№ 345, стр. 78""",
    "C. ДЗ в одной строке предмета": "Алгебра — ДЗ: № 345",
    "D. номер урока отдельно": """2.
Физика
10:25–11:10""",
}

for name, dump in cases.items():
    print("=" * 70)
    print(name)
    print("=" * 70)
    res = parse_screen(dump, trace=True)
    print("   ИТОГ:", res)
    print()
