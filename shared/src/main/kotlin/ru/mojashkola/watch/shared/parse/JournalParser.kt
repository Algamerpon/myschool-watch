package ru.mojashkola.watch.shared.parse

import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.model.SchoolDay
import ru.mojashkola.watch.shared.model.SchoolData
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs

/**
 * Разбор текста экрана «Моей школы».
 *
 * ГЛАВНОЕ ПРАВИЛО (задано явно): урок начинается с цифры, после которой написано
 * слово «урок» — «1 урок», «2 урок», «3-й урок», «Урок 4». Всё, что не подходит
 * под это правило (время 08:30, кабинет 12, оценки), уроком НЕ считается.
 *
 * Разбор идёт по экрану СВЕРХУ ВНИЗ. Как только встретилась отметка следующего
 * урока, предыдущий закрывается, и все последующие строки относятся к новому
 * уроку — ровно то, что видит пользователь.
 *
 * Режим «без метки»: если на экране нет ни одной строки вида «N урок», то
 * подходит вёрстка «N. предмет» — номер с точкой и следующим названием.
 * Это предусмотрено на случай региональных журналов со своим оформлением.
 *
 * ВАЖНО про регулярные выражения: везде `(?iu)`, а не `(?i)`.
 * В Java `(?i)` включает CASE_INSENSITIVE только для ASCII, поэтому «Урок»
 * не совпало бы с «урок». Буква `u` добавляет UNICODE_CASE.
 */
object JournalParser {

    private val timeRange = Regex("""(\d{1,2})[:.](\d{2})\s*[–\-—−]\s*(\d{1,2})[:.](\d{2})""")
    private val roomRx = Regex("""(?iu)(?:каб\.?|кабинет|ауд\.?|класс)\s*([0-9]{1,3}\s?[а-яёa-z]?)""")
    private val teacherRx = Regex("""(?iu)(?:учитель|преподаватель)\s*[:\-–—]?\s*(.+)""")
    private val noise = Regex("""[\s,;|•·»«"']+""")
    private val hwSubjectRx = Regex("""(?iu)\bпо\s+([\p{L}\p{N}\s\-–]{2,40}?)(?=\s*[:—–\-]|$)""")

    /**
     * ОСНОВНАЯ МЕТКА УРОКА: цифра, сразу за ней — слово «урок».
     *
     * В «Моей школе» оно приходит СЛИПШИМСЯ с названием: «6 урокЛитература».
     * Поэтому `\b` после «урок» ставить нельзя — между «к» и «Л» нет границы
     * слова, и метка не находилась бы.
     */
    private val lessonMarker =
        Regex("""(?iu)(?:^|[^\p{L}\d])\s*(\d{1,2})\s*[-–—]?\s*(?:й|ый|ий|ой)?\s*урок""")

    /**
     * «19 уроков», «8 уроков в неделю» — это счётчик, а не метка урока.
     * Встречается в заголовках и подписях, и без этой отсечки создавал бы
     * ложную границу урока.
     */
    private val lessonCounter = Regex("""(?iu)^\s*(?:всего\s+)?(\d{1,2})\s+уроков""")

    /**
     * Метка с точкой: «6. Государственный (башкирский) язык…».
     * Принимается на экране с метками «N урок» только если рядом нет ни времени,
     * ни кабинета — то есть это заголовок урока, а не «9. Выставлена 11 ноя».
     */
    private val numberedDotMarker = Regex("""(?iu)^\s*(\d{1,2})\s*[.)]\s+(.+)$""")

    /**
     * Начало постороннего раздела после уроков: «Выставлена 11 ноя»,
     * «РЕЗУЛЬТАТЫ КЛАССА». Блоков, которые начинают урок, здесь быть не должно,
     * иначе они оборвут весь список («Комментарии», «Замечания» — обычные уроки).
     *
     * «Оценки за неделю» в стоп-лист не входит: в шапке экрана это обычный текст,
     * а не граница раздела — поэтому проверяется только headerNoise от начала строки.
     */
    private val sectionStop = Regex(
        """(?iu)^\s*(?:[•·\-–—]\s*)?(выставлен\w*|результат\w*|итоги|итог\s+класса|""" +
            """рейтинг|посещаемость|средний\s+балл|средняя\s+оценка|итоговые|показатели|""" +
            """школа|мой\s+дневник|лента\s+событий|профиль|настройки)"""
    )

    /**
     * Компактный формат дневника, когда весь урок в одной строке:
     * «2 урок, 08:50 – 09:30, каб. 207, Труд (технология), 5, вес оценки, Домашнее задание, …»
     */
    private val compactLesson = Regex(
        """(?iu)^\s*(\d{1,2})\s*урок\s*,\s*(\d{1,2}[:.]\d{2})\s*[–\-—]\s*(\d{1,2}[:.]\d{2})\s*,\s*""" +
            """(?:каб\.?\s*([^,]+)\s*,\s*)?(.+)$"""
    )

    /** Оценка внутри компактной строки: «5, вес оценки» или «5 (2), вес оценки». */
    private val compactGrade = Regex(
        """(?iu)(?:^|,)\s*([2-5])(?:\s*[(\[]\s*([1-3])\s*[)\]])?\s*,\s*вес\s+оценки"""
    )

    /** Домашка внутри компактной строки. */
    private val compactHomework = Regex("""(?iu)домашнее\s+задание\s*,\s*(.+)$""")
    private val bareIndexLine = Regex("""(?iu)^\s*[(\[]?\s*([1-3])\s*[)\]]?\s*$""")

    /**
     * Строка списка оценок: «оценки, вес оценки, Химия, Учебное задание».
     * В отличие от расписания, здесь есть название предмета и вид работы,
     * но нет времени урока.
     */
    private val gradesCombinedRow = Regex(
        """(?iu)^\s*оценки\s*,\s*вес\s+оценки\s*,\s*(.+)$"""
    )

    /** Выбранный день в полосе недели: «Пн, 30, 30» (число повторяется). */
    private val selectedDayStrip = Regex(
        """(?iu)^\s*(Пн|Вт|Ср|Чт|Пт|Сб|Вс)\s*,\s*(\d{1,2})\s*(?:,\s*(\d{1,2})\s*)?$"""
    )

    /** Заголовок дня на экране оценок: «30 НОЯБРЯ». */
    private val dayHeader = Regex(
        """(?iu)^\s*(\d{1,2})\s+(январ[яь]|феврал[яь]|март[а]?|апрел[яь]|ма[яй]|""" +
            """июн[яь]|июл[яь]|август[а]?|сентябр[яь]|октябр[яь]|ноябр[яь]|декабр[яь])\s*$"""
    )

    /**
     * Заголовок урока в дневнике: «Пятница 4 дек».
     *
     * Днём недели вперёд приложение подписывает выбранный день, когда открыт
     * конкретный урок. Без этого разбора уроки чужого дня писались на «сегодня»,
     * и в дне оказывалось «8 + 7» уроков.
     */
    private val lessonDayHeader = Regex(
        """(?iu)^\s*(?:понедельник|вторник|среда|четверг|пятница|суббота|воскресенье)\s*,?\s*""" +
            """(\d{1,2})\s+(янв|фев|мар|апр|ма[йя]|июн|июл|авг|сен|окт|ноя|дек)[а-яё]*\.?\s*$"""
    )

    private val russianMonths = mapOf(
        "январ" to 1, "феврал" to 2, "март" to 3, "апрел" to 4,
        "ма" to 5, "июн" to 6, "июл" to 7, "август" to 8,
        "сентябр" to 9, "октябр" to 10, "ноябр" to 11, "декабр" to 12
    )

    /** Короткие месяцы из заголовка урока: «4 дек». */
    private val shortMonths = mapOf(
        "янв" to 1, "фев" to 2, "мар" to 3, "апр" to 4,
        "май" to 5, "мая" to 5, "июн" to 6, "июл" to 7, "авг" to 8,
        "сен" to 9, "окт" to 10, "ноя" to 11, "дек" to 12
    )

    private val russianWeekdays = mapOf(
        "пн" to DayOfWeek.MONDAY, "вт" to DayOfWeek.TUESDAY,
        "ср" to DayOfWeek.WEDNESDAY, "чт" to DayOfWeek.THURSDAY,
        "пт" to DayOfWeek.FRIDAY, "сб" to DayOfWeek.SATURDAY,
        "вс" to DayOfWeek.SUNDAY
    )

    /**
     * Инициалы из профиля: в дереве доступности аватар отдаёт отдельным узлом
     * «ИИ» (Иван Иванов). Без отсечки этот узел становился последним уроком,
     * а цифры оценок приклеивались к нему.
     */
    private val initialsLine = Regex("""^(?:[А-ЯЁ]\.?\s*){2,3}$""")

    /** Короткие настоящие названия предметов, которые нельзя путать с инициалами. */
    private val shortSubjectAllow = setOf("обж", "изо", "фк", "мхк", "бжд", "орксэ")

    /**
     * Строки шапки и профиля: «аватар, Иван Иванов, Ученик», «Профиль»,
     * «Поделиться расписанием», «Урок уже начался!». Из-за них профиль
     * превращался в последний урок.
     */
    private val junkLine = Regex(
        """(?iu)^\s*(?:аватар\b|инициал\w*|ученик\b|профиль\b|поделиться\s+расписанием|""" +
            """урок\s+уже\s+начался|сегодня\b|вес\s+оценки|внеурочная\s+деятельность\b|""" +
            """расписание\b|оценки\b|задания\b|предмет\w*\b)"""
    )

    /**
     * Оценка отдельной строкой: «5», «4», «4/5», «зачёт».
     * Оценка может иметь индекс — «5 (2)», «4 (1)»; индекс сохраняется рядом.
     */
    private val gradeLine = Regex(
        """(?iu)^\s*(?:оценка\s*[:\-–—]?\s*)?([2-5](?:\s*[,/]\s*[2-5])*|зач[её]т|не\s*зач[её]т|""" +
            """н/а|осв\.?)\s*(?:[(\[]\s*([1-3])\s*[)\]])?\s*$"""
    )

    /**
     * Оценка в конце строки: «Классный час 8А — 4», «15:00–15:45 · каб. 308 — 5».
     * `[2-9]` — четвёрки и двойки тоже оценки; `(?!\s*[–—]\s*\d{1,2}\s*:)` не даёт
     * принять хвост времени «… 12:10» за оценку. Вторая группа — индекс оценки.
     */
    private val trailingGrade = Regex(
        """(?iu)(?<!\d)[\s\-–—:·|]+(?:каб\.?\s*[0-9]{1,3}\s?[а-яёa-z]?\s*[-–—:·|]*\s*)?(?:оценка\s*[:\-–—]?\s*)?(?<!\d)([2-5](?:\s*[,/]\s*[2-5])?|зач[её]т|н/а)(?:\s*[(\[]\s*([1-3])\s*[)\]])?(?!\s*[–—]\s*\d{1,2}\s*:)\s*\.?\s*$"""
    )

    /** Заголовки, которые не являются названием урока. */
    private val headerNoise = Regex(
        """(?iu)^(результат\w*|выставлен\w*|оценки\s+за|итоги|рейтинг|посещаем)"""
    )
    /** Обратный порядок: «Урок 4», «Урок № 4». */
    private val lessonMarkerReversed = Regex("""(?iu)\bурок(?:а|у|ом|е|и|ов)?\s*(?:№\s*)?(\d{1,2})\b""")

    /** Режим «без метки»: «1. Алгебра» — номер с точкой, за которым идёт название. */
    private val numberedSubject = Regex("""(?iu)^\s*(\d{1,2})\s*[.)]\s*(.+)$""")

    /** Метка «5.» или «5)» без названия: номер приходит отдельным узлом дерева. */
    private val bareNumberMarker = Regex("""(?iu)^\s*(\d{1,2})\s*[.)]\s*$""")

    /** Общая подпись «Урок» — не название предмета. */
    private val placeholderSubject = Regex("""(?iu)^\s*урок(?:\s*\d{1,2})?\s*$""")

    /** Отметка перемены: «перемена», «большая перемена», «перерыв». */
    private val breakMarker = Regex("""(?iu)^(?:[\s\-–—•·]*)(перемена|перерыв|большая\s+перемена|обед|обеденный\s+перерыв)\b""")

    /** Ярлык без текста: «Домашнее задание» отдельным узлом перед самим заданием. */
    /** Отдельный чип «Контрольная работа», «Диктант», «Зачёт» в карточке урока. */
    private val controlLabel = Regex(
        """(?iu)(контрольн(?:ая|ый|ого|ому)?\s*(?:работа|диктант|срез)?|самостоятельн(?:ая|ый)\s+работа|""" +
            """проверочн(?:ая|ый)\s+работа|зач[её]т|диктант|итоговое\s+(?:собеседование|сочинение))"""
    )

    private val hwLabelOnly = Regex("""(?iu)^(домашнее\s+задание|домашняя\s+работа|задание\s+на\s+дом|домашка|дз)\s*[:\-–—]?\s*$""")

    /** Домашка ищется и в начале строки, и после другого текста («Предмет — ДЗ: …»). */
    private val hwAnywhere = Regex("""(?iu)(?:домашнее\s+задание|домашняя\s+работа|домашка|(?:^|[\s|:;(])дз)\s*[:\-–—]?\s*(.+)$""")

    /** Строки, с которых начинается домашнее задание без ярлыка («Упр. 210», «№ 345»). */
    private val hwTextStart = Regex("""(?iu)^(№|№\s*\d|упр\.?|упражнение|стр\.?|страница|пар\.?|параграф|задача|задачи|п\.\s*\d)""")

    /** Строки-подсказки, в которых не бывает названия предмета. */
    private val schoolNoise = Regex("""(?iu)(домашн|задани|оцен[кч]|балл|отметк|кабинет|каб\.|учител|срок)""")

    private val ignoredLines = setOf(
        "расписание", "дневник", "назад", "сегодня", "завтра", "неделя",
        "понедельник", "вторник", "среда", "четверг", "пятница", "суббота", "воскресенье",
        "оценки", "домашнее задание", "задания", "урок", "уроки", "меню", "профиль", "настройки",
        "моя школа", "главная", "уведомления", "сообщения", "перемена", "перерыв"
    )

    private val dayLabel = Regex("""(?iu)\b(понедельник|вторник|сред[ау]|четверг|пятниц[ау]|суббот[ау]|воскресенье|сегодня|завтра)\b""")
    private val monthLabel = Regex("""(?iu)\b(январ[яья]?|феврал[яья]?|март[а]?|апрел[яья]?|ма[яй]|июн[яья]?|июл[яья]?|август[а]?|сентябр[яья]?|октябр[яья]?|ноябр[яья]?|декабр[яья]?)\b""")
    private val dateNumber = Regex("""\d{1,2}[.\s]""")

    data class HomeworkNotice(val subject: String, val text: String)

    /**
     * Разбирает текст экрана СВЕРХУ ВНИЗ.
     *
     * Урок начинается с метки «N урок» (или «Урок N»). Всё, что идёт после метки
     * до следующей метки, относится к этому уроку: время, кабинет, учитель,
     * домашнее задание. Встретилась следующая метка — предыдущий урок закрыт,
     * и в списке начинается новая строка.
     *
     * Если на экране нет ни одной метки «N урок», включается режим «N. предмет»:
     * номер с точкой, а название — остаток строки или следующая строка.
     */
    fun parseScreen(raw: String, date: String): SchoolDay {
        // Дерево доступности часто содержит один и тот же текст несколько раз:
        // подряд идущие дубликаты и целые повторённые блоки убираем сразу.
        val rawLines = raw
            .split('\n', '\r')
            .map { it.replace(Regex("""\s+"""), " ").trim() }
            .filter { it.isNotEmpty() }
            .dedupeAdjacent()
            .dropWholeBlockDuplicates()
            // После уроков идут профиль и блоки оценок. Если их не отрезать,
            // «АГ» из профиля становится уроком, а чужие индексы разъезжаются.
            .cutAtSectionBoundary()

        // «1 2 3 … 9» из нижней навигации — не индексы оценок.
        val lines = rawLines.withoutDigitScale()

        // Вкладка «Оценки» — это отдельный экран: предметы и оценки без времени,
        // но с явной датой. Его нельзя разбирать как расписание, иначе дата
        // («30 ноября») становится уроком, а оценки уезжают на «сегодня».
        if (looksLikeGradesScreen(lines)) {
            parseGradesDay(lines, date)?.let { return it }
        }

        // Дата выбранного дня. На экране расписания её видно по полосе недели
        // («Пн, 30, 30»), на экране оценок — по заголовку («30 НОЯБРЯ»).
        // Без этого оценки за прошлый день попадали на сегодняшние уроки.
        val screenDate = detectScreenDate(lines, date)

        val hasMarkers = lines.any { findMarker(it) != null }

        // Блок весов в конце экрана не привязан ни к одному уроку. Его нельзя
        // приклеивать к последней карточке: тогда оценка уезжает не на свой
        // предмет. Отделяем хвостовой блок и раздаём индексы только там, где
        // привязка однозначна.
        val trailingPairs = lines.trailingWeightPairs()

        // Основной формат дневника: весь урок одной строкой. Он полнее остальных
        // представлений, поэтому если он есть — берём уроки только из него.
        val compact = parseCompactLessons(lines)

        val bodyLines = when {
            // В компактном режиме уроки уже содержат оценки, поэтому любой
            // хвостовой набор троек — это общий блок весов.
            compact.isNotEmpty() -> lines.withoutTrailingWeightTriples()
            // Без компактных строк одиночная тройка в конце — скорее оценка
            // последней карточки, чем общий блок.
            trailingPairs.size >= 2 -> lines.withoutTrailingWeightTriples()
            else -> lines
        }

        if (compact.isNotEmpty()) {
            val blocks = splitIntoBlocks(bodyLines, hasMarkers)
            val filled = fillGradesFromBlocks(compact, blocks)
            return SchoolDay(
                date = screenDate,
                lessons = settleDates(applyGradeWeights(filled, trailingPairs)).dropJunkLessons(),
                updatedAt = System.currentTimeMillis()
            )
        }

        // Без компактных строк блоки карточек — единственный источник.
        val blocks = splitIntoBlocks(bodyLines, hasMarkers)

        // Блок, из которого не получился урок, НЕ отдаём предыдущему уроку.
        // Раньше «осиротевшие» цифры приклеивались к последнему уроку, и оценки
        // уезжали не на свой предмет. Лучше не показать оценку, чем показать
        // её под чужим уроком.
        val lessons = mutableListOf<Lesson>()
        for (block in blocks) {
            val parsed = parseBlock(block) ?: continue
            lessons.add(parsed)
        }

        val result = if (hasMarkers) lessons else lessons.ifEmpty { listOfNotNull(parseBlock(bodyLines)) }
        return SchoolDay(
            date = screenDate,
            lessons = settleDates(applyGradeWeights(result, trailingPairs)).dropJunkLessons(),
            updatedAt = System.currentTimeMillis()
        )
    }

    // --- Экран «Оценки» и дата выбранного дня --------------------------------

    /**
     * Похоже ли это на вкладку «Оценки»: список предметов с оценками,
     * без времени уроков. Признаки — сортировка «По дате / По предмету»
     * и строки вида «оценки, вес оценки, Химия, Учебное задание».
     */
    private fun looksLikeGradesScreen(lines: List<String>): Boolean {
        var sorters = 0
        var combinedRows = 0
        for (line in lines) {
            if (line.equals("По дате", ignoreCase = true) ||
                line.equals("По предмету", ignoreCase = true)
            ) {
                sorters++
            }
            if (gradesCombinedRow.matches(line)) combinedRows++
        }
        return combinedRows > 0 || sorters >= 2
    }

    /**
     * Разбирает экран «Оценки».
     *
     * Предметы идут в том же порядке, что и пары «оценка / вес» в конце списка.
     * Привязка по порядку здесь надёжна: это один визуальный список, а не
     * разрозненные блоки дерева. Именно поэтому экран оценок нельзя разбирать
     * общим механизмом весов — там порядок теряется.
     */
    private fun parseGradesDay(lines: List<String>, fallbackDate: String): SchoolDay? {
        val dateIso = detectScreenDate(lines, fallbackDate)

        val subjects = mutableListOf<String>()
        for (line in lines) {
            val m = gradesCombinedRow.matchEntire(line) ?: continue
            val parts = m.groupValues[1].split(',').map { it.trim() }.filter { it.isNotEmpty() }
            val subject = parts.firstOrNull() ?: continue
            if (subject.length < 2) continue
            if (looksLikeDateLabel(subject)) continue
            if (subject.contains("оценк", ignoreCase = true)) continue
            if (!subjects.contains(subject)) subjects.add(subject)
        }
        if (subjects.isEmpty()) return null

        val pairs = collectGradePairs(lines)
        if (pairs.isEmpty()) return null

        val bySubject = LinkedHashMap<String, MutableList<String>>()
        val count = minOf(subjects.size, pairs.size)
        for (i in 0 until count) {
            val (value, index) = pairs[i]
            val grade = if (index.isBlank()) value else "$value ($index)"
            bySubject.getOrPut(subjects[i]) { mutableListOf() }.add(grade)
        }
        if (bySubject.isEmpty()) return null

        val lessons = bySubject.entries.mapIndexed { _, (subject, grades) ->
            Lesson(
                // У экрана «Оценки» нет надёжного порядка уроков, поэтому номер
                // не задаём: иначе при склейке с расписанием тот же предмет
                // выглядит как другой урок и появляется дубль.
                index = 0,
                subject = subject,
                grade = grades.joinToString(", "),
                source = "screen"
            )
        }
        return SchoolDay(date = dateIso, lessons = lessons, updatedAt = System.currentTimeMillis())
    }

    /**
     * Пары «оценка → вес» из конца списка оценок:
     * «5», «оценки», «1», «вес оценки» (иногда без строки «оценки»).
     */
    private fun collectGradePairs(lines: List<String>): List<Pair<String, String>> {
        val pairs = mutableListOf<Pair<String, String>>()
        var i = 0
        while (i <= lines.size - 4) {
            val value = gradeLine.matchEntire(lines[i])?.groupValues?.get(1)?.trim()
            val label = lines[i + 1]
            val index = bareIndexLine.matchEntire(lines[i + 2])?.groupValues?.get(1)
            val marker = lines[i + 3]
            if (value != null && index != null &&
                label.contains("оценк", ignoreCase = true) &&
                marker.contains("вес оценки", ignoreCase = true)
            ) {
                pairs.add(value to index)
                i += 4
            } else {
                i++
            }
        }
        if (pairs.isNotEmpty()) return pairs

        var j = 0
        while (j <= lines.size - 3) {
            val value = gradeLine.matchEntire(lines[j])?.groupValues?.get(1)?.trim()
            val index = bareIndexLine.matchEntire(lines[j + 1])?.groupValues?.get(1)
            val marker = lines[j + 2].contains("вес оценки", ignoreCase = true)
            if (value != null && index != null && marker) {
                pairs.add(value to index)
                j += 3
            } else {
                j++
            }
        }
        return pairs
    }

    /**
     * Дата выбранного дня: заголовок «30 НОЯБРЯ» или повторённый номер
     * в полосе недели («Пн, 30, 30»). Если ничего не нашли — оставляем дату,
     * переданную вызывающим кодом.
     */
    private fun detectScreenDate(lines: List<String>, fallbackDate: String): String {
        val today = runCatching { LocalDate.parse(fallbackDate) }.getOrElse { LocalDate.now() }

        detectDayHeader(lines, today)?.let { return it.toString() }
        detectLessonDayHeader(lines, today)?.let { return it.toString() }
        detectSelectedWeekDay(lines, today)?.let { return it.toString() }
        return fallbackDate
    }

    private fun detectLessonDayHeader(lines: List<String>, today: LocalDate): LocalDate? {
        for (line in lines) {
            val m = lessonDayHeader.matchEntire(line) ?: continue
            val day = m.groupValues[1].toIntOrNull() ?: continue
            val month = shortMonths[m.groupValues[2].lowercase().take(3)] ?: continue
            nearestDate(today, month, day)?.let { return it }
        }
        return null
    }

    private fun detectDayHeader(lines: List<String>, today: LocalDate): LocalDate? {
        for (line in lines) {
            val m = dayHeader.matchEntire(line) ?: continue
            val day = m.groupValues[1].toIntOrNull() ?: continue
            val monthKey = m.groupValues[2].lowercase().take(6)
            val month = russianMonths.entries
                .firstOrNull { monthKey.startsWith(it.key) }
                ?.value ?: continue
            nearestDate(today, month, day)?.let { return it }
        }
        return null
    }

    private fun nearestDate(today: LocalDate, month: Int, day: Int): LocalDate? {
        val variants = listOf(today.year - 1, today.year, today.year + 1)
            .mapNotNull { year ->
                runCatching { LocalDate.of(year, month, day) }.getOrNull()
            }
        return variants.minByOrNull { abs(java.time.temporal.ChronoUnit.DAYS.between(today, it)) }
    }

    private fun detectSelectedWeekDay(lines: List<String>, today: LocalDate): LocalDate? {
        for (line in lines) {
            val m = selectedDayStrip.matchEntire(line) ?: continue
            val duplicate = m.groupValues[3]
            // Выбранный день приложение рисует дважды: «Пн, 30, 30». Остальные
            // дни полосы идут по одному числу («Пн, 30») и выбранными не являются.
            // Иначе 2 декабря парсер выбирал понедельник 30 ноября.
            if (duplicate.isEmpty() || duplicate != m.groupValues[2]) continue
            val dow = russianWeekdays[m.groupValues[1].lowercase()] ?: continue
            val day = m.groupValues[2].toIntOrNull() ?: continue
            // Ищем ближайший день с таким числом и днём недели, а не первый
            // из диапазона: иначе «Пн, 30» в декабре могло выбрать 30 марта.
            val found = (-370..370).asSequence()
                .map { today.plusDays(it.toLong()) }
                .filter { it.dayOfMonth == day && it.dayOfWeek == dow }
                .minByOrNull { abs(java.time.temporal.ChronoUnit.DAYS.between(today, it)) }
            if (found != null) return found
        }
        return null
    }

    /**
     * Обрезает текст на первом постороннем разделе ПОСЛЕ начала уроков.
     *
     * Профиль, «РЕЗУЛЬТАТЫ КЛАССА», «Выставлена …» и нижняя навигация идут
     * после дневника. Раньше их цифры попадали в общий блок весов и раздавались
     * реальным оценкам, из-за чего индексы путались.
     */
    private fun List<String>.cutAtSectionBoundary(): List<String> {
        var seenLesson = false
        for (i in indices) {
            val line = this[i]
            if (!seenLesson && (
                    findMarker(line) != null ||
                        timeRange.containsMatchIn(line) ||
                        findDotMarker(line) != null
                    )
            ) {
                seenLesson = true
            }
            if (seenLesson && isSectionHeader(line)) return subList(0, i)
        }
        return this
    }

    /** Инициалы из профиля («АГ», «А. Г.»), а не название урока. */
    private fun isInitialsToken(line: String): Boolean {
        val t = line.trim()
        if (!initialsLine.matches(t)) return false
        return t.filter { it.isLetter() }.lowercase() !in shortSubjectAllow
    }

    /**
     * Блок состоит только из профиля/инициалов/служебных подписей.
     * Его оценки нельзя приклеивать к предыдущему уроку.
     */
    private fun isUiOnlyBlock(block: List<String>): Boolean {
        if (block.isEmpty()) return true
        if (block.firstOrNull()?.let { isInitialsToken(it) } == true) return true
        return block.any { line ->
            line.contains("Профиль", ignoreCase = true) ||
                line.contains("аватар", ignoreCase = true) ||
                line.contains("инициалы", ignoreCase = true) ||
                line.contains("Поделиться расписанием", ignoreCase = true) ||
                line.contains("Урок уже начался", ignoreCase = true)
        }
    }

    /**
     * Убирает из результата уроки-инициалы профиля и «уроки» без названия.
     *
     * «Урок» — это подпись интерфейса, а не предмет. Раньше такой блок собирал
     * в себя домашку всех карточек ниже, потому что метки «5.» не распознавались.
     */
    private fun List<Lesson>.dropJunkLessons(): List<Lesson> = filterNot { lesson ->
        isPlaceholderSubject(lesson.subject) ||
            (lesson.start.isBlank() &&
                lesson.room.isBlank() &&
                lesson.homework.isBlank() &&
                isInitialsToken(lesson.subject))
    }

    /** «Урок», «урок 5» — подпись интерфейса, а не название предмета. */
    private fun isPlaceholderSubject(subject: String): Boolean =
        placeholderSubject.matches(subject.trim())

    /**
     * Разбор компактных строк «N урок, время, каб., предмет, [оценка, вес оценки], [ДЗ, …]».
     *
     * Возвращает пустой список, если такого формата на экране нет.
     */
    private fun parseCompactLessons(lines: List<String>): List<Lesson> {
        val lessons = mutableListOf<Lesson>()
        for (line in lines) {
            val m = compactLesson.matchEntire(line) ?: continue
            val number = m.groupValues[1].toIntOrNull() ?: continue
            val start = clock(m.groupValues[2].substringBefore(':').substringBefore('.'),
                m.groupValues[2].substringAfter(':').substringAfter('.'))
            val end = clock(m.groupValues[3].substringBefore(':').substringBefore('.'),
                m.groupValues[3].substringAfter(':').substringAfter('.'))
            val room = m.groupValues[4].trim()
            val tail = m.groupValues[5].trim()

            // Домашка: всё после «Домашнее задание,».
            val hwMatch = compactHomework.find(tail)
            val homework = HomeworkText.clean(collapseRepeats(hwMatch?.groupValues?.get(1)?.trim().orEmpty()))
            val headWithControl = if (hwMatch != null) tail.substring(0, hwMatch.range.first) else tail

            // Контрольная работа — отдельный чип в строке урока. Вырезаем его
            // из головы, иначе он попадёт в название предмета или потеряется
            // совсем: чип идёт между предметом и «Домашнее задание».
            val controlMatch = controlLabel.find(headWithControl)
            val control = controlMatch?.let { cleanControl(it.value) }.orEmpty()
            val head = if (controlMatch != null) {
                headWithControl.removeRange(controlMatch.range)
                    .replace(Regex("""\s*[,;|\-–—]\s*"""), " ")
                    .trim()
            } else {
                headWithControl
            }

            // Оценка: «5, вес оценки» или «5 (2), вес оценки».
            val gradeMatch = compactGrade.find(head)
            val gradeValue = gradeMatch?.groupValues?.get(1)?.trim().orEmpty()
            val gradeIndex = gradeMatch?.groupValues?.getOrNull(2).orEmpty().trim()
            val grade = when {
                gradeValue.isBlank() -> ""
                gradeIndex.isBlank() -> gradeValue
                else -> "$gradeValue ($gradeIndex)"
            }
            val subjectPart = if (gradeMatch != null) head.replace(gradeMatch.value, " ") else head

            val subject = subjectPart
                .split(',')
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() && it.lowercase() != "вес оценки" }
                .orEmpty()

            // Хвост строки может начинаться с оценки/веса, а не с предмета.
            // Не даём цифре стать названием урока.
            if (number !in 1..20 || subject.isBlank()) continue
            if (gradeLine.matches(subject) || bareIndexLine.matches(subject)) continue
            if (!looksLikeSubject(subject)) continue
            lessons.add(
                Lesson(
                    index = number,
                    start = start,
                    end = end,
                    subject = cleanSubject(subject),
                    room = room,
                    homework = homework,
                    grade = grade,
                    control = control,
                    source = "screen"
                )
            )
        }
        return lessons
    }

    /**
     * Убирает хвостовой блок «оценка / индекс / вес оценки».
     *
     * Внизу экрана журнал показывает веса отдельным списком. Привязки к уроку
     * у этого списка нет, поэтому в уроки его пускать нельзя. Убираем только
     * непрерывный хвост из таких троек: тройки внутри карточек выше остаются
     * на своих местах.
     */
    private fun List<String>.withoutTrailingWeightTriples(): List<String> {
        var end = size
        var i = size - 3
        while (i >= 0) {
            val value = gradeLine.matchEntire(this[i])?.groupValues?.get(1)?.trim()
            val index = bareIndexLine.matchEntire(this[i + 1])?.groupValues?.get(1)
            val marker = this[i + 2].contains("вес оценки", ignoreCase = true)
            if (value != null && index != null && marker) {
                end = i
                i -= 3
            } else {
                break
            }
        }
        return if (end == size) this else subList(0, end)
    }

    /**
     * Пары «оценка → индекс» из хвостового блока весов. Собираем их отдельно,
     * чтобы потом раздать только однозначным оценкам, а не всему экрану.
     */
    private fun List<String>.trailingWeightPairs(): List<Pair<String, String>> {
        val pairs = mutableListOf<Pair<String, String>>()
        var i = size - 3
        while (i >= 0) {
            val value = gradeLine.matchEntire(this[i])?.groupValues?.get(1)?.trim()
            val index = bareIndexLine.matchEntire(this[i + 1])?.groupValues?.get(1)
            val marker = this[i + 2].contains("вес оценки", ignoreCase = true)
            if (value != null && index != null && marker) {
                pairs.add(0, value to index)
                i -= 3
            } else {
                break
            }
        }
        return pairs
    }

    /**
     * Шкала/навигация из цифр «1 2 3 … 9» — не индексы оценок.
     *
     * Если такую последовательность оставить, первая же цифра «1» приклеится
     * к последней оценке урока, и вместо настоящего веса «2» появится «1».
     */
    private fun List<String>.withoutDigitScale(): List<String> {
        val drop = BooleanArray(size)
        var i = 0
        while (i < size) {
            var j = i
            var expected = 1
            while (j < size && this[j].trim() == expected.toString()) {
                j++
                expected++
            }
            if (j - i >= 4) {
                for (k in i until j) drop[k] = true
                i = j
            } else {
                i++
            }
        }
        return filterIndexed { index, _ -> !drop[index] }
    }

    /**
     * Компактная строка иногда не содержит оценку — она приходит отдельным
     * узлом ниже. Добираем такие оценки из блоков, чтобы веса не сдвигались.
     */
    private fun fillGradesFromBlocks(compact: List<Lesson>, blocks: List<List<String>>): List<Lesson> {
        val fromBlocks = blocks
            .filterNot { isUiOnlyBlock(it) }
            .mapNotNull { parseBlock(it) }
            .filter { it.grade.isNotBlank() || it.control.isNotBlank() }
        if (fromBlocks.isEmpty()) return compact

        return compact.map { lesson ->
            val matches = fromBlocks.filter { sameGradeSlot(lesson, it) }
            if (matches.isEmpty()) return@map lesson
            // Одна и та же строка урока встречается и в компактном виде, и
            // карточкой. Если в карточке рядом с оценкой есть индекс, он важнее
            // строки без индекса, поэтому берём лучший из совпавших блоков,
            // а не первый попавшийся.
            val source = matches.firstOrNull {
                !hasGradeIndex(lesson.grade) && hasGradeIndex(it.grade) &&
                    sameGradeValues(lesson.grade, it.grade)
            } ?: matches.first()
            when {
                lesson.grade.isBlank() -> lesson.copy(grade = source.grade)
                // В карточке индекс часто лежит рядом с оценкой, а в компактной
                // строке его нет. Индекс из карточки точнее общего блока весов.
                !hasGradeIndex(lesson.grade) && hasGradeIndex(source.grade) &&
                    sameGradeValues(lesson.grade, source.grade) -> lesson.copy(grade = source.grade)
                else -> lesson
            }.let { merged ->
                // Чип контрольной может быть только в карточке (или только в
                // строке) — не теряем его при склейке двух представлений.
                if (merged.control.isBlank() && source.control.isNotBlank()) {
                    merged.copy(control = source.control)
                } else {
                    merged
                }
            }
        }
    }

    /** Один и тот же урок в компактной строке и в блоке-карточке. */
    private fun sameGradeSlot(a: Lesson, b: Lesson): Boolean {
        val aTimed = a.start.isNotBlank() && a.end.isNotBlank()
        val bTimed = b.start.isNotBlank() && b.end.isNotBlank()
        if (aTimed && bTimed) {
            if (a.start != b.start || a.end != b.end) return false
            // Времени недостаточно: при замене/переносе на том же слоте может
            // стоять другой предмет. Оценку от него брать нельзя.
            if (a.subject.isNotBlank() && b.subject.isNotBlank()) {
                return looksSame(a.subject, b.subject)
            }
            return true
        }
        if (a.index <= 0 || a.index != b.index) return false
        if (a.subject.isNotBlank() && b.subject.isNotBlank()) {
            return looksSame(a.subject, b.subject)
        }
        return true
    }

    private fun gradeValues(grade: String): List<String> =
        grade.split(',').map { it.substringBefore('(').trim() }.filter { it.isNotEmpty() }

    private fun hasGradeIndex(grade: String): Boolean =
        Regex("""\(\s*[1-3]\s*\)""").containsMatchIn(grade)

    private fun sameGradeValues(a: String, b: String): Boolean {
        val x = gradeValues(a)
        val y = gradeValues(b)
        return x.isNotEmpty() && x == y
    }

    /**
     * Индексы («вес оценки») из хвостового блока.
     *
     * Привязку применяем только к однозначным случаям: значение встречается
     * ровно у одной оценки экрана и ровно у одной пары весов. Если на экране
     * две «5» и веса 5/1, 5/2 — непонятно, какая пара чья, поэтому не трогаем
     * оценки вообще. Лучше «5» без индекса, чем чужая «5 (2)».
     */
    private fun applyGradeWeights(
        lessons: List<Lesson>,
        pairs: List<Pair<String, String>>
    ): List<Lesson> {
        if (pairs.isEmpty() || lessons.isEmpty()) return lessons

        data class Spot(
            val lessonPos: Int,
            val value: String,
            val gradePos: Int,
            val existingIndex: String?
        )

        val spots = mutableListOf<Spot>()
        lessons.forEachIndexed { lessonPos, lesson ->
            lesson.grade.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                .forEachIndexed { gradePos, part ->
                    val value = part.substringBefore('(').trim()
                    val index = Regex("""\(\s*([1-3])\s*\)""")
                        .find(part)?.groupValues?.getOrNull(1)
                    if (value.isNotEmpty()) spots.add(Spot(lessonPos, value, gradePos, index))
                }
        }
        if (spots.isEmpty()) return lessons

        val remaining = pairs.toMutableList()
        val assigned = mutableMapOf<Pair<Int, Int>, String>()

        // Явно указанный в строке урока индекс забирает свою пару.
        spots.filter { it.existingIndex != null }.forEach { spot ->
            val at = remaining.indexOfFirst {
                it.first == spot.value && it.second == spot.existingIndex
            }
            if (at >= 0) remaining.removeAt(at)
        }

        // Остальные индексы — только когда значение однозначно.
        spots.filter { it.existingIndex == null }
            .groupBy { it.value }
            .forEach { (value, sameValueSpots) ->
                val sameValuePairs = remaining.filter { it.first == value }
                if (sameValueSpots.size == 1 && sameValuePairs.size == 1) {
                    val spot = sameValueSpots.single()
                    val pair = sameValuePairs.single()
                    assigned[spot.lessonPos to spot.gradePos] = pair.second
                    remaining.remove(pair)
                }
            }
        if (assigned.isEmpty()) return lessons

        return lessons.mapIndexed outer@{ lessonPos, lesson ->
            val parts = lesson.grade.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty()) return@outer lesson
            val rebuilt = parts.mapIndexed inner@{ gradePos, part ->
                val index = assigned[lessonPos to gradePos] ?: return@inner part
                val value = part.substringBefore('(').trim()
                if (part.contains('(')) part else "$value ($index)"
            }
            lesson.copy(grade = rebuilt.joinToString(", "))
        }
    }

    /**
     * ФАЗА 1 — нарезка экрана на блоки.
     *
     * Блок начинается с метки урока: «N урок» (в том числе слипшееся «6 урокЛитература»)
     * или «N. Название». Всё до следующей метки относится к этому блоку. Посторонний
     * раздел («Выставлена 11 ноя», «РЕЗУЛЬТАТЫ КЛАССА») закрывает разбор.
     */
    private fun splitIntoBlocks(lines: List<String>, hasMarkers: Boolean): List<List<String>> {
        val blocks = mutableListOf<MutableList<String>>()
        var head: List<String>? = null
        // После инициалов профиля («АГ») идут цифры оценок, которые к урокам
        // отношения не имеют. Пропускаем всё до следующей настоящей метки.
        var skipTail = false

        for ((i, line) in lines.withIndex()) {
            // Строки шапки/профиля уроком не считаются и блок не начинают.
            if (junkLine.containsMatchIn(line)) continue

            // Посторонний раздел закрывает список уроков, но только если уроки
            // уже начались. Иначе «Средний балл» в шапке экрана оборвал бы всё.
            if (isSectionHeader(line)) {
                if (blocks.isNotEmpty()) break else continue
            }
            if (breakMarker.containsMatchIn(line)) continue

            val marker = findMarker(line)
            if (marker != null) {
                skipTail = false
                blocks.add(mutableListOf(line))
                head = null
                continue
            }

            if (skipTail) continue
            if (isInitialsToken(line)) {
                skipTail = true
                continue
            }

            // «5.» отдельным узлом: номер урока без названия. Блок начинается только
            // если ниже идёт предмет, время или кабинет — иначе это пункт оценок
            // или постороннего раздела.
            val bare = findBareMarker(line)
            if (bare != null && startsLessonBlock(lines, i)) {
                blocks.add(mutableListOf(line))
                head = null
                continue
            }

            if (hasMarkers) {
                // Название могло остаться только в ярлыке — блок уже начат меткой.
                blocks.lastOrNull()?.add(line)
                continue
            }

            // Режим без меток: «1. Название». Строка начинает урок, если под ней
            // время/кабинет, следующий урок или это последняя строка экрана.
            val dotted = findDotMarker(line)
            val next = lines.getOrNull(i + 1)
            val nextStartsBlock = next == null ||
                timeRange.containsMatchIn(next) || roomRx.containsMatchIn(next) ||
                findDotMarker(next) != null
            if (dotted != null && nextStartsBlock && looksLikeSubject(dotted.second)) {
                blocks.add(mutableListOf(line))
                head = null
                continue
            }

            if (blocks.isEmpty()) {
                head = (head.orEmpty() + line)
            } else {
                blocks.last().add(line)
            }
        }

        // Строки над первым уроком («Расписание», «Среда») — тоже блок-кандидат:
        // в режиме без меток урок может быть набран без номера.
        if (head != null && !hasMarkers) blocks.add(0, head.toMutableList())
        return blocks
    }

    /**
     * Тройка «5 / 2 / вес оценки» внутри карточки урока означает «оценка 5,
     * вес 2». Сворачиваем её в одну строку «5 (2)», чтобы индекс не мог
     * превратиться в отдельную оценку и не уехать на соседний урок.
     */
    private fun normalizeWeightTriples(block: List<String>): List<String> {
        val out = ArrayList<String>(block.size)
        var i = 0
        while (i < block.size) {
            val value = gradeLine.matchEntire(block[i])?.groupValues?.get(1)?.trim()
            val index = block.getOrNull(i + 1)
                ?.let { bareIndexLine.matchEntire(it)?.groupValues?.getOrNull(1) }
            val marker = block.getOrNull(i + 2)?.contains("вес оценки", ignoreCase = true) == true
            if (value != null && index != null && marker) {
                out.add("$value ($index)")
                i += 3
            } else {
                out.add(block[i])
                i++
            }
        }
        return out
    }

    /** ФАЗА 2 и 3 — вытащить поля из блока и собрать урок. */
    private fun parseBlock(rawBlock: List<String>): Lesson? {
        val block = normalizeWeightTriples(rawBlock)
        val m = RowBuilder()

        // Метка: номер урока + возможное название прямо в строке ярлыка.
        val first = block.firstOrNull().orEmpty()
        findMarker(first)?.let { marker ->
            m.number = marker
            m.numbered = true
            // Название из ярлыка «6 урокЛитература» берём ТОЛЬКО как запасной вариант:
            // если ниже придёт чистая ячейка «Литература», она важнее (см. subject).
            subjectAfterMarker(first).takeIf { it.isNotBlank() }?.let { m.fallbackSubject = it }
        }
        findDotMarker(first)?.let { (n, rest) ->
            m.number = n
            m.numbered = true
            val clean = extractGrade(rest, m).first
            if (clean.isNotBlank()) m.notes += clean
        }
        if (m.number == 0) {
            findBareMarker(first)?.let { n ->
                m.number = n
                m.numbered = true
            }
        }
        // Метка не найдена — название берём из строки, только если это не дата
        // и не заголовок: иначе «1 декабря» превращался в урок.
        if (m.number == 0 && m.notes.isEmpty()) {
            block.firstOrNull { isRealSubject(it) }?.let { m.notes += it }
        }

        for (line in block) {
            if (line == first && m.number > 0) {
                // Строку-метку уже разобрали, но время/кабинет в ней могут быть.
                if (timeRange.containsMatchIn(line) || roomRx.containsMatchIn(line)) {
                    applyDetails(line, m)
                }
                continue
            }
            if (m.number == 0 && line == m.notes.firstOrNull()) continue
            applyContent(line, m)
        }

        // Запасное название из ярлыка — только если чистой ячейки так и не было.
        if (m.subject.isBlank()) m.fallbackSubject?.let { m.notes.add(0, it) }

        return if (m.numbered) m.build() else m.buildRelaxed()
    }

    /**
     * Годится ли строка в название урока.
     *
     * Отсекает даты («1 декабря», «Сегодня»), ярлыки с номером урока
     * («6 урокЛитература») и заголовки разделов — из-за них в расписание
     * попадали сегодняшняя дата и текст ярлыка.
     */
    private fun isRealSubject(line: String): Boolean {
        if (!looksLikeSubject(line)) return false
        if (findMarker(line) != null) return false
        if (looksLikeDateLabel(line)) return false
        if (numberedDotMarker.containsMatchIn(line)) return false
        // «Контрольная работа» — чип урока, а не название предмета.
        if (controlLabel.containsMatchIn(line)) return false
        // Шапка и профиль («аватар, Иван Иванов, Ученик») уроком не являются.
        if (junkLine.containsMatchIn(line)) return false
        return true
    }

    /** «Контрольная работа» — чип урока, а не название предмета. */
    private fun cleanControl(value: String): String = value
        .trim()
        .replace(Regex("""\s+"""), " ")
        .replaceFirstChar { ch -> ch.uppercase() }

    /** Служебная строка: только время с кабинетом, без названия. */
    private fun isSlotOnly(line: String): Boolean {
        if (!timeRange.containsMatchIn(line)) return false
        var rest = line.replace(timeRange.find(line)!!.value, " ")
        roomRx.find(line)?.let { rest = rest.replace(it.value, " ") }
        teacherRx.find(line)?.let { rest = rest.replace(it.value, " ") }
        rest = rest.replace(Regex("""[\s\-–—:·|,.()]+"""), "")
        return rest.isBlank() || !looksLikeSubject(rest)
    }

    /** Одна строка внутри урока: время, кабинет, учитель, домашка, оценка или название. */
    private fun applyContent(line: String, m: RowBuilder) {
        if (!m.hasContent() && m.number <= 0) return

        // 1. Контрольная работа — отдельный красный чип, не домашка и не оценка.
        //    Чип может стоять и отдельной строкой, и в одной строке с предметом
        //    («Алгебра Контрольная работа»): тогда вырезаем только сам чип,
        //    а остаток разбираем как название предмета.
        var text = line
        val chips = controlLabel.findAll(text).toList()
        if (chips.isNotEmpty()) {
            val chip = cleanControl(chips.first().value)
            // Экран иногда отдаёт тот же чип несколько раз — не копим его.
            if (!m.control.contains(chip, ignoreCase = true)) {
                m.control = joinText(m.control, chip)
            }
            // Вырезаем все повторы чипа, остаток строки — название предмета.
            chips.asReversed().forEach { text = text.removeRange(it.range) }
            text = text.replace(Regex("""\s*[,;|\-–—]\s*"""), " ").trim()
            if (text.isEmpty()) return
        }

        // 2. Домашка — самая приоритетная проверка: «ДЗ: …», «Домашнее задание …».
        val hwFound = hwAnywhere.find(text)
        val hwText = HomeworkText.clean(hwFound?.groupValues?.get(1)?.trim().orEmpty())
        if (hwFound != null && hwText.length >= 2) {
            m.homework = joinText(m.homework, hwText)
            return
        }
        if (hwLabelOnly.matches(text)) {
            m.hwLabelSeen = true
            return
        }
        if (m.hwLabelSeen) {
            val cleaned = HomeworkText.clean(text)
            if (cleaned.isNotEmpty()) m.homework = joinText(m.homework, cleaned)
            m.hwLabelSeen = false
            return
        }

        // 2. Индекс оценки отдельной строкой: после «5» приходит «1», «2» или «3».
        //    Не приклеиваем его сразу: в дереве доступности индексы иногда идут
        //    группой после всех оценок («5», «4», «1», «2»). Тогда пары нужно
        //    восстановить по порядку, иначе вторая оценка получает индекс 1.
        val bareIndex = bareIndexLine.matchEntire(text)?.groupValues?.getOrNull(1)
        if (bareIndex != null && m.canAcceptBareIndex()) {
            m.addBareIndex(bareIndex)
            return
        }

        // 3. Оценка отдельной строкой: «5», «4/5», «зачёт», «5 (2)».
        val whole = gradeLine.matchEntire(text)
        if (whole != null) {
            addGrade(m, whole.groupValues[1].trim(), whole.groupValues.getOrNull(2).orEmpty())
            return
        }

        // 3. Служебная строка: время, кабинет, учитель. Оценка может стоять в ней же.
        if (applyDetails(text, m)) {
            addGradeFromTrailing(text, m)
            return
        }

        // 4. Название урока; оценка в конце строки переезжает в поле grade.
        //    Строку-ярлык «6 урокЛитература» в название не пускаем — иначе в
        //    пункте появлялось «6 урок литература» вместо «Литература».
        if (isRealSubject(text)) {
            val (rest, found) = extractGrade(text, m)
            m.notes += (if (found) rest else text).trim()
        }
    }

    /**
     * Достаёт оценку из строки и возвращает остаток.
     *
     * Понимает «5», «4/5», «зачёт», «5 (2)» — с индексом оценки в скобках.
     * Индекс сохраняется рядом с оценкой: «5 (2)».
     */
    private fun extractGrade(text: String, m: RowBuilder): Pair<String, Boolean> {
        val whole = gradeLine.matchEntire(text)
        if (whole != null) {
            addGrade(m, whole.groupValues[1].trim())
            return "" to true
        }
        val found = trailingGrade.find(text) ?: return text to false
        val before = text.substring(0, found.range.first).trim()
        if (before.isEmpty()) return text to false
        addGrade(m, found.groupValues[1].trim(), found.groupValues.getOrNull(2).orEmpty())
        return before.trim('-', '–', '—', ':', ',', '·', '|', ' ') to true
    }

    /** Голая оценка в конце строки со временем: «15:00–15:45 · каб. 308 — 4». */
    private fun addGradeFromTrailing(text: String, m: RowBuilder) {
        val found = trailingGrade.find(text) ?: return
        val before = text.substring(0, found.range.first).trim()
        if (before.isEmpty()) return
        addGrade(m, found.groupValues[1].trim(), found.groupValues.getOrNull(2).orEmpty())
    }

    /**
     * «Классный час 8А — 5»: отрезает оценку от названия и запоминает её.
     * Название без оценки попадает в предмет, оценка — в поле grade.
     */
    private fun applyTrailingGrade(text: String, m: RowBuilder): String = extractGrade(text, m).first

    /**
     * Одна оценка к уроку.
     *
     * Номер пункта «2. История» не должен превращать двойку в пустоту, поэтому
     * сравниваем с номером только когда других названий у урока нет вовсе.
     */
    private fun addGrade(
        m: RowBuilder,
        value: String,
        index: String = "",
        ignoreIndexRule: Boolean = true
    ): Boolean {
        val v = value.trim()
        if (v.isEmpty()) return false
        if (!ignoreIndexRule && m.number in 1..5 && v == m.number.toString() && m.subject.isBlank()) return false
        val idx = index.trim().ifEmpty { null }
        if (m.gradeEntries.any { it.first == v && it.second == idx }) return false
        m.gradeEntries.add(v to idx)
        return true
    }

    /** Несколько оценок за урок: «5» и «4» → «5, 4», повторы не дублируются. */
    private fun joinGrade(existing: String, value: String): String {
        if (value.isBlank()) return existing
        if (existing.isBlank()) return value
        val parts = existing.split(',').map { it.trim() }
        if (parts.contains(value)) return existing
        return (parts + value).joinToString(", ")
    }

    /** Время, кабинет, учитель. Возвращает true, если строка целиком служебная. */
    private fun applyDetails(line: String, m: RowBuilder): Boolean {
        val time = timeRange.find(line)
        if (time != null) {
            if (m.start.isBlank()) {
                m.start = clock(time.groupValues[1], time.groupValues[2])
                m.end = clock(time.groupValues[3], time.groupValues[4])
            }
            // Из «12:30–13:10 · каб. 212» достаём кабинет — раньше, чем
            // вырежем время, иначе номер кабинета может потеряться.
            if (m.room.isBlank()) {
                roomRx.find(line)?.let { m.room = it.groupValues[1].trim() }
            }
            val teacher = teacherRx.find(line)
            if (m.teacher.isBlank() && teacher != null) {
                m.teacher = teacher.groupValues[1].trim()
            }
            // Если кроме времени остался осмысленный текст — это название предмета.
            var rest = line.replace(time.value, " ")
                .replace(Regex("""(?iu)(?:каб\.?|кабинет|ауд\.?|класс)\s*[0-9]{1,3}\s?[а-яёa-z]?"""), " ")
            // Пустую строку replace() вставляет между всеми символами: без
            // проверки «Алгебра» превращалась бы в «А л г е б р а».
            if (teacher != null) rest = rest.replace(teacher.value, " ")
            rest = rest
                .replace(Regex("""\s+"""), " ")
                .trim(' ', '-', '–', '—', ':', ',', '.', '·')
            if (rest.isNotBlank() && looksLikeSubject(rest) && m.subject.isBlank()) {
                m.notes += cleanSubject(rest)
            }
            return true
        }
        val isRoomLine = roomRx.containsMatchIn(line)
        val isTeacherLine = teacherRx.containsMatchIn(line)
        if (m.room.isBlank() && isRoomLine) {
            m.room = roomRx.find(line)?.groupValues?.get(1)?.trim().orEmpty()
        }
        if (m.teacher.isBlank() && isTeacherLine) {
            m.teacher = teacherRx.find(line)?.groupValues?.get(1)?.trim().orEmpty()
        }
        // Строка «каб. 12» или «Учитель: Петрова» — служебная, название не несёт.
        return isRoomLine || isTeacherLine
    }

    /** Ищет метку «N урок» / «Урок N» и возвращает номер. */
    private fun findMarker(line: String): Int? {
        // «19 уроков» — это количество, а не отметка урока.
        if (lessonCounter.containsMatchIn(line)) return null
        lessonMarker.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        lessonMarkerReversed.find(line)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        return null
    }

    /** Метка в виде «6. Название» — возвращает номер и остаток строки. */
    private fun findDotMarker(line: String): Pair<Int, String>? {
        // Заголовок постороннего раздела («12. РЕЗУЛЬТАТЫ КЛАССА») — не урок.
        // Проверяем это здесь, иначе такая строка попадёт в расписание.
        if (isSectionHeader(line)) return null
        if (lessonCounter.containsMatchIn(line)) return null
        if (timeRange.containsMatchIn(line)) return null
        if (roomRx.containsMatchIn(line)) return null
        if (gradeLine.matches(line)) return null
        val m = numberedDotMarker.matchEntire(line) ?: return null
        val n = m.groupValues[1].toIntOrNull() ?: return null
        if (n !in 1..20) return null
        return n to m.groupValues[2].trim()
    }

    /** «5.» без названия — номер урока отдельным узлом дерева. */
    private fun findBareMarker(line: String): Int? {
        if (isSectionHeader(line)) return null
        if (lessonCounter.containsMatchIn(line)) return null
        val m = bareNumberMarker.matchEntire(line) ?: return null
        val n = m.groupValues[1].toIntOrNull() ?: return null
        return if (n in 1..20) n else null
    }

    /** Следующая строка продолжает урок: предмет, время или кабинет. */
    private fun startsLessonBlock(lines: List<String>, index: Int): Boolean {
        val next = lines.getOrNull(index + 1) ?: return false
        return isRealSubject(next) ||
            timeRange.containsMatchIn(next) ||
            roomRx.containsMatchIn(next)
    }

    /**
     * Строка начинает посторонний раздел после уроков.
     *
     * Понимает оба вида: «РЕЗУЛЬТАТЫ КЛАССА», «Выставлена 11 ноя» и нумерованный
     * пункт «12. РЕЗУЛЬТАТЫ КЛАССА». Именно эта проверка не даёт попасть в
     * расписание блокам оценок внизу дневника.
     */
    private fun isSectionHeader(line: String): Boolean {
        if (sectionStop.containsMatchIn(line) || headerNoise.containsMatchIn(line)) return true
        numberedSectionHeader(line)?.let { return true }
        return false
    }

    /** «12. РЕЗУЛЬТАТЫ КЛАССА» — нумерованный пункт постороннего раздела. */
    private fun numberedSectionHeader(line: String): Int? {
        val m = numberedDotMarker.matchEntire(line) ?: return null
        val rest = m.groupValues[2].trim()
        return if (headerNoise.containsMatchIn(rest) || sectionStop.containsMatchIn(rest)) {
            m.groupValues[1].toIntOrNull()
        } else {
            null
        }
    }

    /** Текст после слова «урок» в строке с меткой: «1 урок — Алгебра» -> «Алгебра». */
    private fun afterMarkerText(line: String): String {
        val marker = lessonMarker.find(line) ?: return ""
        return line.substring(marker.range.last + 1)
            .replace(Regex("""^\s*[-–—:.,№]*\s*"""), "")
            .trim()
    }

    /**
     * Название урока из строки-ярлыка «6 урокЛитература» -> «Литература».
     * Нужно, если ячейка урока на экране есть только в этой строке.
     */
    private fun subjectAfterMarker(line: String): String {
        // У «6 урокЛитература» слова «урок» отдельным словом нет — отрезаем
        // сам хвост «урок» плюс склеенное с ним название.
        val tail = line.substringAfter("урок", "")
        val cleaned = tail
            .replace(Regex("""^(?iu)(?:а|у|ом|е|и|ов)?\s*"""), "")
            .replace(Regex("""^[\s\-–—:.,№]*"""), "")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '-', '–', '—', ':', ',', '.')
        return if (looksLikeSubject(cleaned)) cleaned else ""
    }

    /**
     * Строка экрана «Моей школы». Всё, что относится к уроку после его метки
     * (время, кабинет, домашка), копится в [LessonBuilder].
     */
    private class RowBuilder {
        var number: Int = 0
        var numbered: Boolean = false
        var start: String = ""
        var end: String = ""
        var room: String = ""
        var teacher: String = ""
        var homework: String = ""
        /** Контрольная работа урока — отдельно от домашки и оценки. */
        var control: String = ""
        /** Оценки урока парами «значение + индекс»: («5», «2»), («4», null). */
        val gradeEntries: MutableList<Pair<String, String?>> = mutableListOf()
        /** Индексы, пришедшие отдельными строками: (сколько оценок уже было, индекс). */
        private val bareIndices: MutableList<Pair<Int, String>> = mutableListOf()
        var fallbackSubject: String? = null
        var hwLabelSeen: Boolean = false
        val notes: MutableList<String> = mutableListOf()

        /** Есть ли оценка, которой ещё можно отдать отдельный индекс. */
        fun canAcceptBareIndex(): Boolean =
            gradeEntries.count { it.second == null } > bareIndices.size

        fun addBareIndex(value: String) {
            bareIndices.add(gradeEntries.size to value)
        }

        /** «5 (2), 4 (1)» — индекс печатается рядом с оценкой, как в журнале. */
        val grade: String
            get() = resolvedGrades().joinToString(", ") { (value, index) ->
                if (index == null) value else "$value ($index)"
            }

        /**
         * Раздаёт индексы, пришедшие отдельными строками.
         *
         * Индекс видит только оценки, которые были ДО него. Если индексов
         * пришло столько же, сколько оценок, пары идут по порядку («5», «4»,
         * «1», «2» → 5 (1), 4 (2)); если индекс один, он относится к последней
         * оценке; если индексов больше, лишние не превращаются в оценки.
         */
        private fun resolvedGrades(): List<Pair<String, String?>> {
            if (bareIndices.isEmpty()) return gradeEntries
            val assigned = gradeEntries.map { it.second }.toMutableList()
            var i = 0
            while (i < bareIndices.size) {
                val gradeCount = bareIndices[i].first
                val values = mutableListOf<String>()
                while (i < bareIndices.size && bareIndices[i].first == gradeCount) {
                    values.add(bareIndices[i].second)
                    i++
                }
                val candidates = (0 until minOf(gradeCount, assigned.size))
                    .filter { assigned[it] == null }
                if (candidates.isEmpty()) continue

                if (values.size == 1) {
                    assigned[candidates.last()] = values[0]
                } else {
                    val targets = if (values.size <= candidates.size) {
                        candidates.takeLast(values.size)
                    } else {
                        candidates
                    }
                    targets.forEachIndexed { pos, gradePos ->
                        assigned[gradePos] = values[pos]
                    }
                }
            }
            return gradeEntries.mapIndexed { pos, entry -> entry.first to assigned[pos] }
        }

        val subject: String
            get() = notes.firstOrNull { it.isNotBlank() }.orEmpty()

        fun hasContent(): Boolean =
            start.isNotBlank() || room.isNotBlank() || teacher.isNotBlank() ||
                homework.isNotBlank() || notes.any { it.isNotBlank() }

        /** Строка считается уроком, только если у неё есть номер и название предмета. */
        fun build(): Lesson? {
            val name = subject
            if (number <= 0 || name.isBlank()) return null
            return Lesson(
                index = number,
                start = start,
                end = end,
                subject = name,
                room = room,
                teacher = teacher,
                homework = homework,
                grade = grade,
                control = control,
                source = "screen"
            )
        }

        /**
         * Режим без меток: нужен номер или хотя бы время/домашка.
         *
         * Одной оценки недостаточно: в профиле и на экране оценок «АГ» с
         * цифрами — это не урок. Настоящая строка расписания всегда несёт
         * время, а ДЗ приходит к уже найденному уроку.
         */
        fun buildRelaxed(): Lesson? {
            val name = subject
            if (name.isBlank()) return null
            val hasEvidence = number > 0 || start.isNotBlank() || homework.isNotBlank()
            if (!hasEvidence) return null
            return Lesson(
                index = number,
                start = start,
                end = end,
                subject = name,
                room = room,
                teacher = teacher,
                homework = homework,
                grade = grade,
                control = control,
                source = "screen"
            )
        }
    }


    /** Соседние одинаковые строки — самый частый вид дубля в дереве доступности. */
    private fun List<String>.dedupeAdjacent(): List<String> {
        val out = ArrayList<String>(size)
        for (line in this) if (out.lastOrNull() != line) out.add(line)
        return out
    }

    /**
     * Иногда всё содержимое приходит дважды подряд: [заголовок, 1., Алгебра, 08:30–09:15, …]
     * повторяется целиком. Если вторая половина списка совпадает с первой — оставляем одну.
     */
    private fun List<String>.dropWholeBlockDuplicates(): List<String> {
        val n = size
        if (n % 2 != 0) return this
        val half = n / 2
        val first = subList(0, half)
        val second = subList(half, n)
        return if (first == second) second else this
    }

    /** Убирает названия дней недели/месяцев из поля предмета. */
    private fun settleDates(lessons: List<Lesson>): List<Lesson> =        lessons
            .map { lesson -> lesson.copy(subject = if (looksLikeDateLabel(lesson.subject)) "" else lesson.subject) }
            .sortedBy { it.index }

    private fun looksLikeDateLabel(value: String): Boolean {
        val v = value.lowercase().trim()
        if (v.isEmpty()) return false
        // Отсекаем только явную дату: «среда», «30 ноября», «сегодня, 30.11».
        // «Русский язык» или «История» сюда не попадают.
        val hasDate = dateNumber.containsMatchIn(v)
        val hasDay = dayLabel.containsMatchIn(v)
        val hasMonth = monthLabel.containsMatchIn(v)
        return (hasDay && (hasMonth || hasDate)) || (hasMonth && hasDate)
    }

    /**
     * Последняя линия обороны против дублей: один и тот же урок (то же время,
     * тот же предмет, тот же номер) не должен показываться дважды, даже если
     * парсер создал его из разных узлов. Слияние идёт «мягко» — название
     * предмета и кабинет дополняются, а не теряются.
     */
    fun dedupe(lessons: List<Lesson>): List<Lesson> {
        val result = ArrayList<Lesson>(lessons.size)
        for (lesson in lessons) {
            val existingIndex = result.indexOfFirst { sameLesson(it, lesson) }
            if (existingIndex < 0) {
                result.add(lesson)
                continue
            }
            val existing = result[existingIndex]
            result[existingIndex] = existing.copy(
                start = existing.start.ifBlank { lesson.start },
                end = existing.end.ifBlank { lesson.end },
                subject = when {
                    existing.subject.isBlank() -> lesson.subject
                    lesson.subject.isBlank() -> existing.subject
                    lesson.subject.length > existing.subject.length -> lesson.subject
                    else -> existing.subject
                },
                room = existing.room.ifBlank { lesson.room },
                teacher = existing.teacher.ifBlank { lesson.teacher },
                homework = when {
                    existing.homework.isBlank() -> lesson.homework
                    lesson.homework.isBlank() -> existing.homework
                    existing.homework.contains(lesson.homework) -> existing.homework
                    lesson.homework.contains(existing.homework) -> lesson.homework
                    else -> joinTextKeepingHomework(existing.homework, lesson.homework)
                },
                // Оценку не теряем при склейке дублей, но и не смешиваем
                // разные значения: если они противоречат, оставляем уже
                // известное, а не переносим чужое.
                grade = when {
                    existing.grade.isBlank() -> lesson.grade
                    lesson.grade.isBlank() -> existing.grade
                    else -> existing.grade
                },
                // Контрольная работа — отдельный чип: при склейке не теряем.
                control = when {
                    existing.control.isBlank() -> lesson.control
                    lesson.control.isBlank() -> existing.control
                    existing.control.contains(lesson.control) -> existing.control
                    lesson.control.contains(existing.control) -> lesson.control
                    else -> joinTextKeepingHomework(existing.control, lesson.control)
                }
            )
        }
        return result.sortedBy { it.index }
    }

    private fun sameLesson(a: Lesson, b: Lesson): Boolean {
        val sameTime = a.start.isNotBlank() && a.start == b.start && a.end == b.end
        val sameName = a.subject.isNotBlank() && b.subject.isNotBlank() && looksSame(a.subject, b.subject)
        val bothBlankSubject = a.subject.isBlank() && b.subject.isBlank()
        val sameSlot = a.index > 0 && a.index == b.index && !bothBlankSubject
        val untimedName = a.start.isBlank() && b.start.isBlank() && sameName &&
            (a.index == 0 || b.index == 0)

        // Один урок, если:
        //  - совпало время и предмет (типичный дубль узлов);
        //  - совпало время, а у одной из записей предмет пустой (добор данных);
        //  - совпал номер урока и предмет не противоречит (вёрстка без времени:
        //    «1. Алгебра» / «2. История» — время не мешает склеить);
        //  - оба без времени и с одним предметом (оценки с экрана «Оценки»).
        return when {
            sameTime -> sameName || bothBlankSubject
            untimedName -> true
            sameSlot -> sameName
            else -> false
        }
    }

    /** «Алгебра» и «Алгебра (Петрова)» — один предмет: сравниваем по началу. */
    private fun looksSame(a: String, b: String): Boolean {
        val x = a.trim().lowercase()
        val y = b.trim().lowercase()
        if (x == y) return true
        if (x.contains(y) || y.contains(x)) return true
        val n = minOf(x.length, y.length, 4)
        return n >= 4 && x.take(n) == y.take(n)
    }


    /** Склеивает две версии домашки, не повторяя уже присутствующий текст. */
    private fun joinTextKeepingHomework(a: String, b: String): String {
        val partsA = collapseRepeats(a).split(';').map { it.trim() }.filter { it.isNotEmpty() }
        val partsB = collapseRepeats(b).split(';').map { it.trim() }.filter { it.isNotEmpty() }
        val merged = LinkedHashSet(partsA)
        partsB.forEach { part -> if (merged.none { it.contains(part) || part.contains(it) }) merged.add(part) }
        return merged.joinToString("; ")
    }

    /** Понимает пуши вида «Домашнее задание по алгебре: № 123, стр. 45». */
    fun parseHomeworkNotice(title: String, body: String): HomeworkNotice? {
        val t = title.trim()
        val b = body.trim()
        val lower = "$t $b".lowercase()
        val looksLikeHomework = lower.contains("домашн") || lower.contains("задани") || lower.contains("дз")
        if (!looksLikeHomework) return null

        val subject = hwSubjectRx.find(t)?.groupValues?.get(1)?.trim()
            ?.trim('-', '–', '—', ':', ',', '.')
            ?.takeIf { it.length >= 2 }
            .orEmpty()

        val text = when {
            b.isNotBlank() && b.length >= 3 -> b
            t.length >= 3 -> t
            else -> return null
        }
        return HomeworkNotice(subject = subject, text = HomeworkText.clean(text))
    }

    private fun clock(h: String, m: String): String =
        "%02d:%02d".format(h.toIntOrNull() ?: 0, m.toIntOrNull() ?: 0)

    private fun looksLikeSubject(line: String): Boolean {
        if (line.length < 2 || line.length > 70) return false
        if (ignoredLines.contains(line.lowercase().trim())) return false
        if (timeRange.containsMatchIn(line)) return false
        if (hwLabelOnly.matches(line)) return false
        // Подписи вида «Домашнее задание», «Оценки за неделю», «Срок сдачи» — не предметы.
        if (schoolNoise.containsMatchIn(line)) return false
        if (hwTextStart.containsMatchIn(line)) return false
        // «РЕЗУЛЬТАТЫ КЛАССА» — блок, а не урок. Проверять sectionStop здесь нельзя:
        // «Классный час» и «СОЧ по литературе» содержат «час» и «соч» — обычные уроки.
        if (headerNoise.containsMatchIn(line)) return false
        val letters = line.count { it.isLetter() }
        return letters >= 2
    }

    private fun cleanSubject(raw: String): String {
        var s = raw
        roomRx.find(s)?.let { s = s.replace(it.value, " ") }
        teacherRx.find(s)?.let { s = s.replace(it.value, " ") }
        s = s.replace(noise, " ").trim()
        s = s.substringBefore("  ").trim()
        s = s.trim('-', '–', '—', ':', ',', '.', ' ')
        return if (s.count { it.isLetter() } >= 2) s else ""
    }

    /**
     * Убирает повтор, пришедший с экрана: дневник иногда отдаёт одну и ту же
     * домашку дважды («Стр. 135 вопрос 8 письменно, Стр. 135 вопрос 8 письменно»).
     * Разные задания через запятую остаются: «№ 569, 571».
     */
    private fun collapseRepeats(text: String): String {
        if (text.isBlank()) return text
        val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val kept = mutableListOf<String>()
        for (part in parts) {
            // Повторяться может и соседний кусок, и весь текст целиком.
            if (kept.any { it.equals(part, ignoreCase = true) }) continue
            kept.add(part)
        }
        return kept.joinToString(", ")
    }

    private fun joinText(a: String, b: String): String =
        if (a.isBlank()) b else if (b.isBlank()) a else "$a; $b"
}

/**
 * Склейка новых данных со старыми.
 *
 * Правило простое и важно: скрин экрана — это СНИМОК, а не список добавлений.
 * Если экран прочитан успешно (в нём есть уроки), он заменяет день целиком,
 * а старые данные подхватываются только как дополнение (домашка, кабинет).
 * Иначе каждый проход прокрутки добавлял бы полный набор уроков ещё раз —
 * именно поэтому цикл «13 → 15» и рос.
 */
object SchoolMerger {

    private const val SOURCE_MANUAL = "manual"

    fun merge(
        current: SchoolData,
        incoming: SchoolDay,
        source: String,
        now: Long = System.currentTimeMillis()
    ): SchoolData {
        if (incoming.lessons.isEmpty()) return current

        val previousAll = current.days[incoming.date]
        // Ручное расписание — это скелет дня. Его нельзя выбрасывать только
        // потому, что дневник показывает другие время/предметы: иначе вместе
        // с ним пропадут и уже подтянутые домашка с оценками.
        val manualDay = previousAll?.lessons?.any { it.source == SOURCE_MANUAL } == true
        // Если дату на экране определить не удалось, другой день приходит под
        // той же датой, и раньше его уроки прибавлялись к уже прочитанным
        // («8 + 7 = 15»). Несовпадение нескольких уроков на тех же номерах
        // означает новый снимок другого дня: он заменяет день целиком.
        val previous = if (manualDay) previousAll else previousAll?.takeUnless { looksLikeAnotherDay(it, incoming) }

        // Index не уникален: при сборке из отдельных узлов несколько уроков
        // получают номер 1. Поэтому склеиваем по СОДЕРЖАНИЮ (время + предмет),
        // а номер считаем производным от порядка.
        val orderedIncoming = incoming.lessons.sortedBy { it.index }
        val matchOf = arrayOfNulls<Lesson>(orderedIncoming.size)
        val usedOld = HashSet<Int>()

        fun oldIndexMatching(predicate: (Lesson) -> Boolean): Int? =
            previous?.lessons?.indices?.firstOrNull { it !in usedOld && predicate(previous.lessons[it]) }

        orderedIncoming.forEachIndexed { pos, fresh ->
            val idx = oldIndexMatching { sameSlot(it, fresh) }
                ?: oldIndexMatching { sameManualSlot(it, fresh) }
            if (idx != null) {
                usedOld += idx
                matchOf[pos] = previous!!.lessons[idx]
            }
        }

        // Перенос урока на другое время: предмет тот же, но время изменилось.
        // Совпадать может только уникальное название — иначе две литературы
        // в одном дне схлопнулись бы в одну.
        val unmatchedFresh = orderedIncoming.indices.filter { matchOf[it] == null }
        for (pos in unmatchedFresh) {
            val fresh = orderedIncoming[pos]
            if (fresh.subject.isBlank()) continue
            val freshCount = unmatchedFresh.count {
                sameSubject(orderedIncoming[it].subject, fresh.subject)
            }
            val oldCandidates = previous?.lessons?.indices
                ?.filter { it !in usedOld && sameSubject(previous.lessons[it].subject, fresh.subject) }
                .orEmpty()
            if (freshCount == 1 && oldCandidates.size == 1) {
                usedOld += oldCandidates.single()
                matchOf[pos] = previous!!.lessons[oldCandidates.single()]
            }
        }

        // Урок, который был на этом времени раньше, заменён: его больше нет.
        // Иначе вместе с новым предметом в дне оставался старый.
        val freshStarts = orderedIncoming.map { it.start }.filter { it.isNotBlank() }.toSet()

        val result = ArrayList<Lesson>()
        orderedIncoming.forEachIndexed { pos, fresh ->
            val old = matchOf[pos]
            result.add(
                if (old != null && old.source == SOURCE_MANUAL) {
                    // Ручной урок остаётся ручным: сохраняем его время и кабинет,
                    // а из дневника забираем домашку, оценку и официальное
                    // название предмета. Иначе опечатка с фото («Физка»,
                    // «История Росссии») так и оставалась бы в расписании.
                    fresh.copy(
                        start = old.start.ifBlank { fresh.start },
                        end = old.end.ifBlank { fresh.end },
                        subject = fresh.subject.ifBlank { old.subject },
                        room = old.room.ifBlank { fresh.room },
                        teacher = old.teacher.ifBlank { fresh.teacher },
                        homework = fresh.homework.ifBlank { old.homework },
                        homeworkDue = fresh.homeworkDue.ifBlank { old.homeworkDue },
                        grade = fresh.grade.ifBlank { old.grade },
                        control = fresh.control.ifBlank { old.control },
                        source = SOURCE_MANUAL
                    )
                } else {
                    fresh.copy(
                        start = fresh.start.ifBlank { old?.start.orEmpty() },
                        end = fresh.end.ifBlank { old?.end.orEmpty() },
                        subject = fresh.subject.ifBlank { old?.subject.orEmpty() },
                        room = fresh.room.ifBlank { old?.room.orEmpty() },
                        teacher = fresh.teacher.ifBlank { old?.teacher.orEmpty() },
                        homework = fresh.homework.ifBlank { old?.homework.orEmpty() },
                        homeworkDue = fresh.homeworkDue.ifBlank { old?.homeworkDue.orEmpty() },
                        grade = fresh.grade.ifBlank { old?.grade.orEmpty() },
                        control = fresh.control.ifBlank { old?.control.orEmpty() },
                        source = source
                    )
                }
            )
        }

        // Уроки, которых на этом скрине не было, но которые были раньше, сохраняем —
        // экран может быть прокручен не целиком. Фантом без названия («Урок»)
        // не сохраняем: иначе он живёт в кеше и собирает в себя чужую домашку.
        previous?.lessons?.forEachIndexed { i, old ->
            if (i in usedOld) return@forEachIndexed
            if (isPhantom(old)) return@forEachIndexed
            if (old.start.isNotBlank() && old.start in freshStarts) {
                // На этом времени экран показал другой предмет — старый урок
                // заменён и оставаться в дне не должен. Это касается и ручного
                // дня: если в нём записана «Химия» на 08:00, а дневник говорит
                // «Физика», права школа, а не опечатка.
                return@forEachIndexed
            }
            if (result.none { sameSlot(it, old) || (old.source == SOURCE_MANUAL && sameManualSlot(old, it)) }) {
                result.add(old)
            }
        }

        val ordered = JournalParser.dedupe(result)
            .filterNot { isPhantom(it) }
            .sortedWith(compareBy({ it.start.ifBlank { "99:99" } }, { it.index }, { it.subject }))
            .mapIndexed { i, lesson -> lesson.copy(index = i + 1) }

        val day = SchoolDay(date = incoming.date, lessons = ordered, updatedAt = now)
        return current.copy(
            days = current.days + (incoming.date to day),
            updatedAt = now,
            source = source
        )
    }

    /**
     * Похож ли сохранённый день на другой день недели, прочитанный под той же
     * датой. Один несовпавший урок — это замена или перенос внутри дня;
     * два и больше — уже другое расписание.
     */
    private fun looksLikeAnotherDay(previous: SchoolDay, incoming: SchoolDay): Boolean {
        var conflicts = 0
        for (old in previous.lessons) {
            if (old.index <= 0) continue
            val fresh = incoming.lessons.firstOrNull { it.index == old.index } ?: continue
            val timeChanged = old.start.isNotBlank() && fresh.start.isNotBlank() &&
                old.start != fresh.start
            val subjectChanged = old.subject.isNotBlank() && fresh.subject.isNotBlank() &&
                !sameSubject(old.subject, fresh.subject)
            if (timeChanged || subjectChanged) conflicts++
        }
        return conflicts >= 2
    }

    /** Урок без названия («Урок») или пустой — фантом из старого кеша. */
    private fun isPhantom(lesson: Lesson): Boolean {
        val subject = lesson.subject.trim()
        return subject.isEmpty() || Regex("""(?iu)^урок(?:\s*\d{1,2})?$""").matches(subject)
    }

    /**
     * Один и тот же урок.
     *
     * Одного времени мало: на том же слоте после замены может стоять другой
     * предмет. Если предметы известны и различаются — это разные уроки, и
     * оценку от старого нельзя переносить на новый.
     */
    private fun sameSlot(a: Lesson, b: Lesson): Boolean {
        val aTimed = a.start.isNotBlank()
        val bTimed = b.start.isNotBlank()
        val subjectMatches =
            a.subject.isNotBlank() && b.subject.isNotBlank() && sameSubject(a.subject, b.subject)

        if (aTimed && bTimed) {
            if (a.start != b.start) return false
            if (a.end.isNotBlank() && b.end.isNotBlank() && a.end != b.end) return false
            if (a.subject.isNotBlank() && b.subject.isNotBlank()) return subjectMatches
            return true
        }
        if (!aTimed && !bTimed) {
            // У записей без времени (экран «Оценки») номер урока нестабилен:
            // он зависит от того, сколько уроков уже накопилось. Склеиваем
            // по предмету, иначе один и тот же предмет появляется дважды.
            if (subjectMatches) return true
            return a.subject.isBlank() && b.subject.isBlank() &&
                a.index > 0 && a.index == b.index
        }
        // Один урок с временем, другой без: сопоставляем только по предмету.
        return subjectMatches
    }

    /**
     * Совпадение ручного урока с уроком из дневника.
     *
     * В ручном расписании время могло быть записано иначе (или не записано
     * совсем), поэтому кроме точного слота пробуем номер урока и предмет.
     * Это нужно, чтобы домашка и оценки из дневника попадали в уже созданный
     * вручную день, а не создавали второй такой же урок.
     */
    private fun sameManualSlot(old: Lesson, fresh: Lesson): Boolean {
        if (old.source != SOURCE_MANUAL) return false
        // Сверка по символам: названия в дневнике и в ручном расписании
        // могут отличаться мелочами («группа Ивановой ЛК» и «Ивановой ЛК»).
        val subjectMatches = old.subject.isNotBlank() && fresh.subject.isNotBlank() &&
            (sameSubject(old.subject, fresh.subject) ||
                ScheduleMatcher.similar(old.subject, fresh.subject))
        val indexMatches = old.index > 0 && fresh.index > 0 && old.index == fresh.index
        val timeMatches = old.start.isNotBlank() && fresh.start.isNotBlank() && old.start == fresh.start
        val timeClose = old.start.isNotBlank() && fresh.start.isNotBlank() &&
            abs(minutesOf(old.start) - minutesOf(fresh.start)) <= 10

        // Не переносим данные между разными предметами: если оба предмета известны
        // и не похожи, совпадение по номеру/времени не считается.
        if (!subjectMatches && old.subject.isNotBlank() && fresh.subject.isNotBlank()) return false
        if (indexMatches || timeMatches || timeClose) return true
        // Если время в ручном уроке не заполнено, предмет — единственный ориентир.
        return subjectMatches && (old.start.isBlank() || fresh.start.isBlank())
    }

    private fun minutesOf(time: String): Int {
        val parts = time.split(':')
        val hours = parts.getOrNull(0)?.toIntOrNull() ?: 0
        val minutes = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return hours * 60 + minutes
    }

    /**
     * Сохраняет расписание, введённое вручную.
     *
     * Ручной день заменяет уроки этого дня, но не стирает домашку и оценки,
     * которые уже были получены из дневника: они переносятся на совпавшие
     * по предмету/времени уроки. Так ручное расписание работает как скелет,
     * который дневник постепенно заполняет.
     */
    fun upsertManual(
        current: SchoolData,
        day: SchoolDay,
        now: Long = System.currentTimeMillis()
    ): SchoolData {
        if (day.lessons.isEmpty()) return removeDay(current, day.date, now)

        val previous = current.days[day.date]?.lessons.orEmpty()
        val usedOld = HashSet<Int>()

        val lessons = day.lessons
            .sortedBy { it.index }
            .mapIndexed { i, manual ->
                val oldIndex = previous.indices.firstOrNull { index ->
                    index !in usedOld && (
                        sameSlot(previous[index], manual) ||
                            sameSubject(previous[index].subject, manual.subject) ||
                            ScheduleMatcher.similar(previous[index].subject, manual.subject) ||
                            (previous[index].index > 0 && previous[index].index == manual.index &&
                                (previous[index].subject.isBlank() || manual.subject.isBlank() ||
                                    sameSubject(previous[index].subject, manual.subject) ||
                                    ScheduleMatcher.similar(previous[index].subject, manual.subject)))
                        )
                }
                if (oldIndex != null) usedOld.add(oldIndex)
                val old = oldIndex?.let { previous[it] }

                manual.copy(
                    index = if (manual.index > 0) manual.index else i + 1,
                    start = manual.start.ifBlank { old?.start.orEmpty() },
                    end = manual.end.ifBlank { old?.end.orEmpty() },
                    subject = manual.subject.ifBlank { old?.subject.orEmpty() },
                    room = manual.room.ifBlank { old?.room.orEmpty() },
                    teacher = manual.teacher.ifBlank { old?.teacher.orEmpty() },
                    homework = manual.homework.ifBlank { old?.homework.orEmpty() },
                    homeworkDue = manual.homeworkDue.ifBlank { old?.homeworkDue.orEmpty() },
                    grade = manual.grade.ifBlank { old?.grade.orEmpty() },
                    control = manual.control.ifBlank { old?.control.orEmpty() },
                    source = SOURCE_MANUAL
                )
            }
            .sortedWith(compareBy({ it.start.ifBlank { "99:99" } }, { it.index }))
            .mapIndexed { i, lesson -> lesson.copy(index = i + 1) }

        val updated = SchoolDay(date = day.date, lessons = lessons, updatedAt = now)
        return current.copy(
            days = current.days + (day.date to updated),
            updatedAt = now,
            source = SOURCE_MANUAL
        )
    }

    /** Удаляет день целиком — например, если ручное расписание ввели не туда. */
    fun removeDay(
        current: SchoolData,
        date: String,
        now: Long = System.currentTimeMillis()
    ): SchoolData {
        if (date !in current.days) return current
        return current.copy(
            days = current.days - date,
            updatedAt = now,
            source = SOURCE_MANUAL
        )
    }

    /**
     * Прикрепляет домашку из уведомления к подходящему уроку.
     * Если предмет не угадывается — кладём в первый урок без домашки.
     */
    fun attachHomework(
        current: SchoolData,
        date: String,
        subjectHint: String,
        homework: String,
        now: Long = System.currentTimeMillis()
    ): SchoolData {
        val day = current.days[date] ?: return current
        if (day.lessons.isEmpty()) return current

        val target = day.lessons.firstOrNull { l -> sameSubject(l.subject, subjectHint) }
            ?: day.lessons.firstOrNull { ScheduleMatcher.similar(it.subject, subjectHint) }
            ?: day.lessons.firstOrNull { it.homework.isBlank() }

        if (target == null) return current

        val updatedLessons = day.lessons.map { l ->
            if (l.index == target.index) {
                l.copy(homework = if (l.homework.isBlank()) homework else l.homework + "; " + homework)
            } else l
        }
        val updatedDay = day.copy(lessons = updatedLessons, updatedAt = now)
        return current.copy(days = current.days + (date to updatedDay), updatedAt = now)
    }

    /**
     * «Алгебра» и «по алгебре» должны считаться одним предметом,
     * поэтому сравниваем ещё и по общему началу слова.
     */
    private fun sameSubject(a: String, b: String): Boolean {
        val x = a.trim().lowercase().replace('ё', 'е')
        val y = b.trim().lowercase().replace('ё', 'е')
        if (x.isEmpty() || y.isEmpty()) return false
        if (x.contains(y) || y.contains(x)) return true
        val n = minOf(x.length, y.length, 5)
        return n >= 4 && x.take(n) == y.take(n)
    }
}
