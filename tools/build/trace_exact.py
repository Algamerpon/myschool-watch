"""Точная трассировка: читает дамп и логику напрямую из Kotlin-файлов,
а не из ручной копии, чтобы больше не гадать."""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
KT = os.path.join(
    ROOT, "shared", "src", "main", "kotlin", "ru", "mojashkola",
    "watch", "shared", "parse", "JournalParser.kt"
)
TEST = os.path.join(
    ROOT, "shared", "src", "test", "kotlin", "ru", "mojashkola",
    "watch", "shared", "parse", "JournalParserTest.kt"
)


def kotlin_regexes():
    src = open(KT, encoding="utf-8").read()
    out = {}
    for name, body in re.findall(r'private val (\w+) = Regex\("""(.*?)"""\)', src, re.S):
        out[name] = re.compile(body)
    return out


RX = kotlin_regexes()
print("найдены регулярки:", sorted(RX))


def dump_from_test(name_fragment):
    src = open(TEST, encoding="utf-8").read()
    for block in re.findall(r'val dump = """(.*?)"""\.trimIndent\(\)', src, re.S):
        if name_fragment in block:
            return "\n".join(l.strip() for l in block.split("\n"))
    raise KeyError(name_fragment)


def trace(raw):
    lines = [re.sub(r"\s+", " ", l).strip() for l in raw.replace("\r", "\n").split("\n")]
    lines = [l for l in lines if l]
    for line in lines:
        hits = []
        if RX["hwLabelOnly"].matches(line):
            hits.append("hwLabelOnly")
        if RX["indexOnly"].match(line):
            hits.append("indexOnly")
        hw = RX["hwAnywhere"].search(line)
        if hw:
            hits.append(f"hwAnywhere text={hw.group(1)!r} rest={line[:hw.start()] + line[hw.end():]!r}")
        if RX["timeRange"].search(line):
            hits.append("timeRange")
        hits.append(f"looksLikeSubject={bool(RX['schoolNoise'].search(line) is None and RX['hwTextStart'].search(line) is None and sum(c.isalpha() for c in line) >= 2)}")
        hits.append(f"schoolNoise={bool(RX['schoolNoise'].search(line))} hwTextStart={bool(RX['hwTextStart'].search(line))}")
        print(f"  {line[:40]!r:44} -> {' | '.join(hits)}")


print("\n=== КЕЙС C: 'Алгебра — ДЗ: № 345' ===")
trace("Алгебра — ДЗ: № 345")

print("\n=== КЕЙС: основной dump ===")
d = dump_from_test("Алгебра")
trace(d)
