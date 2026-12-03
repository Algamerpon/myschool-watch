package ru.mojashkola.watch.shared.parse

/**
 * Чистка текста домашнего задания от служебных хвостов дневника.
 *
 * «Моя школа» в конце задания иногда отдаёт отдельным куском пометку
 * «1 для выполнения» или «2 для изучения» — это не часть задания, а счётчик
 * заданий в карточке. В расписании такая строка выглядит мусором, поэтому
 * вырезаем её везде: при разборе экрана и при чтении уже сохранённых данных.
 */
object HomeworkText {

    /** «1 для выполнения», «2 для изучения», «для выполнения» — с числом или без. */
    private val marker = Regex(
        """(?iu)(?:^|(?<=[\s,;.:]))\d*\s*для\s+(?:выполнения|изучения)\b\.?"""
    )

    private val separators = Regex("""\s{2,}""")
    private val dangling = Regex("""^[\s,;.:\-–—]+|[\s,;:\-–—]+$""")

    fun clean(text: String): String {
        if (text.isBlank()) return ""
        val withoutMarker = marker.replace(text, " ")
        return withoutMarker
            .replace(separators, " ")
            .trim()
            .replace(dangling, "")
            .trim()
    }
}
