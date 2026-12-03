package ru.mojashkola.watch.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.googlecode.tesseract.android.TessBaseAPI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.mojashkola.watch.shared.model.Lesson
import ru.mojashkola.watch.shared.parse.ManualScheduleParser
import ru.mojashkola.watch.shared.parse.ScheduleGrid
import java.io.File
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/**
 * Распознавание расписания с фотографии или скриншота дневника.
 *
 * Каждый урок в дневнике — отдельная строка-квадратик: предмет слева,
 * кабинет справа в той же строке. Снимок режется на такие квадратики
 * (тонкие линии таблицы и отступы цвета фона), каждый распознаётся отдельно,
 * поэтому перенос строки внутри урока («Физическая культура») не превращается
 * в два урока, а порядок сверху вниз задаёт номера уроков.
 *
 * Русский язык Tesseract (`rus.traineddata`) лежит в APK в `assets/tessdata`.
 * На Android 10+ файл из APK читать напрямую нельзя, поэтому при первом запуске
 * он копируется в приватный каталог приложения.
 */
object ScheduleOcr {

    private const val LANGUAGE = "rus"
    private const val ASSET = "tessdata/rus.traineddata"
    private const val MIN_TRAINED_DATA = 1_000_000L

    /** Есть ли русский язык в этой сборке: без него распознавание не работает. */
    fun isAvailable(context: Context): Boolean = runCatching {
        context.assets.open(ASSET).close()
        true
    }.getOrDefault(false)

    /** Больше этого снимок не нужен: Tesseract всё равно уменьшает страницу. */
    private const val MAX_SIDE = 1600

    /** Насколько цвет строки должен отличаться от фона, чтобы это был не фон. */
    private const val BACKGROUND_TOLERANCE = 4

    /** Доля одного цвета в строке, чтобы считать строку однотонной. */
    private const val FLAT_SHARE = 0.9f

    /** Цвет линии таблицы отличается от фона снимка сильнее этого. */
    private const val LINE_BRIGHTNESS = 26

    /** Два соседних пикселя одного цвета считаются одним цветом в пределах этого. */
    private const val SAME_COLOUR = 8

    /** Линия таблицы тянется почти через всю ширину снимка. */
    private const val LINE_COVERAGE = 0.85f

    /** Линия таблицы не толще этого. */
    private const val MAX_LINE = 6

    /** Отступ между квадратиками не тоньше этого (2000 px по ширине ≈ 45 dp). */
    private const val MIN_SPACING = 20

    /**
     * Слова интерфейса, которые попали в снимок, но не являются уроками.
     * Остальные заголовки («Расписание», «Понедельник», «3 декабря»)
     * отбрасывает уже [ManualScheduleParser].
     */
    private val notLesson = listOf(
        "главная", "сообщения", "ещё", "еще", "настройки", "профиль", "моя школа", "уведомления"
    )

    /**
     * Распознаёт уроки с фото. Занимает несколько секунд, поэтому выполняется
     * в фоновом потоке; вызывать можно прямо из корутины интерфейса.
     */
    suspend fun recognize(context: Context, uri: Uri): String = withContext(Dispatchers.IO) {
        val dataDir = prepareData(context)
        val loaded = loadBitmap(context, uri)
            ?: throw IllegalStateException("Не удалось открыть картинку")
        val image = prepareBitmap(loaded)

        val tess = TessBaseAPI()
        try {
            if (!tess.init(dataDir.absolutePath, LANGUAGE)) {
                throw IllegalStateException("Русский язык для распознавания не загрузился")
            }
            // Без dpi Tesseract ругается и путает мелкий текст в строках.
            tess.setVariable("user_defined_dpi", "300")
            tess.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK)

            val lessons = ScheduleGrid.assemble(
                findRows(image).map { row ->
                    tess.setImage(row)
                    val value = plainText(tess.getUTF8Text().orEmpty())
                    row.recycle()
                    value
                }
            ).filterNot { isInterfaceRow(it.subject) }

            if (lessons.isEmpty()) {
                // Строки не нашлись (или не разобрались) — читаем фото целиком.
                tess.setImage(image)
                val text = plainText(tess.getUTF8Text().orEmpty())
                if (text.isBlank()) {
                    throw IllegalStateException(
                        "На фото не нашлось текста. Сфотографируйте экран дневника целиком и без наклона."
                    )
                }
                return@withContext text
            }

            lessons.joinToString("\n") { lessonLine(it) }
        } finally {
            image.recycle()
            tess.recycle()
        }
    }

    /**
     * Режет снимок на плитки уроков.
     *
     * Два вида снимков:
     *  - таблица (скриншот Excel/дневника с тонкими линиями) — плиткой считается
     *    каждая полоса между линиями, даже пустая: пустая плитка = пропущенный
     *    урок, и следующие уроки от неё начинаются позже;
     *  - карточки (тёмная тема дневника) — плитки разделены отступом фона,
     *    пустые полосы пропускаем.
     *
     * Внутри плитки текст может переноситься на несколько строк
     * («Физическая / культура») — это по-прежнему один урок.
     */
    private fun findRows(image: Bitmap): List<Bitmap> {
        val width = image.width
        val height = image.height
        if (width < 80 || height < 80) return emptyList()

        val pixels = IntArray(width * height)
        image.getPixels(pixels, 0, width, 0, 0, width, height)

        val background = backgroundColour(pixels, width, height)

        // 1. Главный цвет каждой строки и его доля в строке.
        //
        // Строка с текстом состоит из множества разных цветов, поэтому её
        // главный цвет занимает малую долю ширины. У линии таблицы и у
        // отступа фона вся строка одного цвета — доля близка к единице.
        val rowColour = IntArray(height)
        val rowShare = FloatArray(height)
        val counts = HashMap<Int, Int>()
        for (y in 0 until height) {
            val offset = y * width
            counts.clear()
            var bestBucket = 0
            var bestCount = 0
            for (x in 0 until width) {
                val bucket = bucketOf(pixels[offset + x])
                val count = (counts[bucket] ?: 0) + 1
                counts[bucket] = count
                if (count > bestCount) {
                    bestCount = count
                    bestBucket = bucket
                }
            }
            rowShare[y] = bestCount.toFloat() / width
            rowColour[y] = colourOf(bestBucket)
        }

        // 2. Разделители: линия таблицы или отступ цвета фона.
        //
        // Линия таблицы — тонкая полоса (несколько пикселей), которая
        // отличается по цвету от фона снимка и тянется через всю ширину.
        // Цветная заливка выделенного урока тоже бывает однотонной, но она
        // высокая, поэтому в линию не попадает.
        val separator = BooleanArray(height)
        val lines = mutableListOf<Int>()
        var y = 0
        while (y < height) {
            val colour = rowColour[y]
            val fromBackground = channelDistance(colour, background)
            // Строка не похожа ни на линию, ни на отступ — это текст.
            if (rowShare[y] < FLAT_SHARE && fromBackground < LINE_BRIGHTNESS) {
                y++
                continue
            }
            var end = y
            var coverage = rowShare[y]
            while (end + 1 < height &&
                channelDistance(rowColour[end + 1], colour) <= SAME_COLOUR
            ) {
                end++
                if (rowShare[end] > coverage) coverage = rowShare[end]
            }
            val length = end - y + 1
            val line = fromBackground >= LINE_BRIGHTNESS &&
                length <= MAX_LINE &&
                coverage >= LINE_COVERAGE
            val spacing = fromBackground <= BACKGROUND_TOLERANCE && length >= MIN_SPACING
            if (line) lines += (y + end) / 2
            if (line || spacing) {
                for (index in y..end) separator[index] = true
            }
            y = end + 1
        }

        // Таблица с горизонтальными линиями: каждая полоса между линиями —
        // плитка, в том числе пустая. Иначе пропущенный урок обрезал бы день.
        val tableLines = mergeLines(lines, height)
        if (isEvenTable(tableLines, height)) {
            val table = sliceByLines(pixels, width, height, tableLines)
            if (table.isNotEmpty()) return table
        }

        // 3. Карточки: строки между разделителями — плитки уроков.
        val minHeight = max(16, height / 80)
        val rows = mutableListOf<Bitmap>()
        var start = -1
        for (index in 0..height) {
            val content = index < height && !separator[index]
            if (content) {
                if (start < 0) start = index
            } else if (start >= 0) {
                if (index - start >= minHeight) {
                    rows += Bitmap.createBitmap(
                        pixels,
                        start * width,
                        width,
                        width,
                        index - start,
                        Bitmap.Config.ARGB_8888
                    )
                }
                start = -1
            }
        }
        return rows
    }

    /**
     * Склеивает соседние линии: рамка таблицы часто выглядит как две-три
     * подряд идущие тонкие полосы. Без этого между ними появлялась бы
     * «плитка» высотой в 1–3 пикселя.
     */
    private fun mergeLines(lines: List<Int>, height: Int): List<Int> {
        if (lines.isEmpty()) return lines
        val gap = max(4, height / 200)
        val merged = mutableListOf<Int>()
        var sum = 0
        var count = 0
        var last = Int.MIN_VALUE
        for (value in lines.sorted()) {
            if (count > 0 && value - last > gap) {
                merged += sum / count
                sum = 0
                count = 0
            }
            sum += value
            count++
            last = value
        }
        if (count > 0) merged += sum / count
        return merged
    }

    /**
     * Похоже ли найденное на сетку таблицы: линий много, и они идут не только
     * у верхнего и нижнего края снимка. В карточках дневника нашлась бы лишь
     * пара полос по краям, поэтому такой снимок остаётся в режиме карточек.
     */
    private fun isEvenTable(lines: List<Int>, height: Int): Boolean {
        if (lines.size < 5) return false
        val middle = lines.count { it >= height * 0.2f && it <= height * 0.8f }
        return middle >= 3 && middle * 2 >= lines.size
    }

    /**
     * Полосы между горизонтальными линиями таблицы. Пустая полоса тоже
     * возвращается — она означает пропущенный урок.
     */
    private fun sliceByLines(
        pixels: IntArray,
        width: Int,
        height: Int,
        lines: List<Int>
    ): List<Bitmap> {
        val bounds = mutableListOf<Int>()
        bounds += 0
        bounds += lines.filter { it in 1 until height - 1 }
        bounds += height

        val minHeight = max(16, height / 80)
        val tiles = mutableListOf<Bitmap>()
        for (i in 0 until bounds.size - 1) {
            val top = bounds[i]
            val bottom = bounds[i + 1]
            val size = bottom - top
            if (size < minHeight) continue
            tiles += Bitmap.createBitmap(
                pixels,
                top * width,
                width,
                width,
                size,
                Bitmap.Config.ARGB_8888
            )
        }
        return tiles
    }

    /**
     * Цвет фона берём по краям снимка: строки всегда с отступом от краёв,
     * поэтому там виден именно фон дневника, а не карточка.
     */
    private fun backgroundColour(pixels: IntArray, width: Int, height: Int): Int {
        val counts = HashMap<Int, Int>()
        val sums = HashMap<Int, LongArray>()
        val margin = (width / 20).coerceIn(2, 40)
        var y = 0
        while (y < height) {
            for (x in 0 until margin) {
                for (colour in intArrayOf(pixels[y * width + x], pixels[y * width + width - 1 - x])) {
                    val bucket = bucketOf(colour)
                    counts[bucket] = (counts[bucket] ?: 0) + 1
                    val bucketSum = sums.getOrPut(bucket) { LongArray(3) }
                    bucketSum[0] = bucketSum[0] + Color.red(colour)
                    bucketSum[1] = bucketSum[1] + Color.green(colour)
                    bucketSum[2] = bucketSum[2] + Color.blue(colour)
                }
            }
            y += 5
        }

        val best = counts.maxByOrNull { it.value }?.key ?: 0
        val count = counts[best] ?: 0
        val sum = sums[best] ?: return colourOf(best)
        if (count == 0) return colourOf(best)
        return Color.rgb(
            (sum[0] / count).toInt(),
            (sum[1] / count).toInt(),
            (sum[2] / count).toInt()
        )
    }

    private fun bucketOf(colour: Int): Int =
        ((Color.red(colour) shr 4) shl 8) or
            ((Color.green(colour) shr 4) shl 4) or
            (Color.blue(colour) shr 4)

    private fun colourOf(bucket: Int): Int = Color.rgb(
        ((bucket shr 8) and 0xF) * 16 + 8,
        ((bucket shr 4) and 0xF) * 16 + 8,
        (bucket and 0xF) * 16 + 8
    )

    private fun channelDistance(a: Int, b: Int): Int = maxOf(
        abs(Color.red(a) - Color.red(b)),
        abs(Color.green(a) - Color.green(b)),
        abs(Color.blue(a) - Color.blue(b))
    )

    /** Каталог, внутри которого лежит `tessdata/rus.traineddata`. */
    private fun prepareData(context: Context): File {
        val root = File(context.filesDir, "tesseract")
        val target = File(root, ASSET)
        if (target.length() >= MIN_TRAINED_DATA) return root

        val folder = target.parentFile ?: root
        folder.mkdirs()
        val temp = File(folder, "${target.name}.tmp")
        try {
            context.assets.open(ASSET).use { input ->
                temp.outputStream().use { output -> input.copyTo(output) }
            }
        } catch (e: java.io.IOException) {
            temp.delete()
            throw IllegalStateException(
                "В этой сборке нет русского языка для распознавания. " +
                    "Соберите APK командой python tools/build/build_all.py apk — " +
                    "она сама скачает нужный файл."
            )
        }
        target.delete()
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        return root
    }

    private fun loadBitmap(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver

        // ImageDecoder сам учитывает поворот из EXIF и умеет уменьшать снимок.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val decoded = runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val side = max(info.size.width, info.size.height)
                    if (side > MAX_SIDE) {
                        decoder.setTargetSampleSize(ceil(side / MAX_SIDE.toDouble()).toInt())
                    }
                }
            }.getOrNull()
            if (decoded != null) return decoded
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        }
        val side = max(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (side / (sample * 2) >= MAX_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return runCatching {
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }.getOrNull()
    }

    /**
     * Готовит снимок к распознаванию: уменьшает, переводит в серый цвет и
     * инвертирует тёмную тему. Белый текст на тёмном фоне Tesseract читает
     * заметно хуже, поэтому такой снимок переворачивается в тёмный текст на
     * светлом. Контраст вокруг середины делает тонкие буквы чётче.
     */
    private fun prepareBitmap(source: Bitmap): Bitmap {
        val scaled = scaleDown(source)
        if (scaled !== source) source.recycle()

        val width = scaled.width
        val height = scaled.height
        if (width <= 0 || height <= 0) return scaled

        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        scaled.recycle()

        var sum = 0L
        var count = 0
        var probe = 0
        while (probe < pixels.size) {
            sum += luminance(pixels[probe])
            count++
            probe += 5
        }
        val average = if (count == 0) 255 else (sum / count).toInt()
        val invert = average < 110

        for (index in pixels.indices) {
            var value = luminance(pixels[index])
            if (invert) value = 255 - value
            value = ((value - 128) * 1.35f + 128f).toInt().coerceIn(0, 255)
            pixels[index] = Color.rgb(value, value, value)
        }

        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun scaleDown(source: Bitmap): Bitmap {
        val side = max(source.width, source.height)
        if (side <= MAX_SIDE || side == 0) return source
        val ratio = MAX_SIDE.toFloat() / side
        return Bitmap.createScaledBitmap(
            source,
            (source.width * ratio).toInt().coerceAtLeast(1),
            (source.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }

    private fun plainText(text: String): String = text
        .replace('\u00A0', ' ')
        .lines()
        .map { it.trim() }
        // Строки из одних рамок, стрелок и другого мусора уроком не станут.
        .filter { line -> line.any { it.isLetterOrDigit() } }
        .joinToString("\n")

    /** Похожа ли строка на урок, а не на подпись интерфейса. */
    private fun isInterfaceRow(text: String): Boolean {
        if (text.count { it.isLetter() } < 2) return true
        val value = text.lowercase()
        return notLesson.any { value.contains(it) }
    }

    /** Строка для поля уроков: потом её же разбирает [ManualScheduleParser]. */
    private fun lessonLine(lesson: Lesson): String = buildString {
        append(lesson.index).append(". ")
        if (lesson.timeLabel.isNotBlank()) append(lesson.timeLabel).append(' ')
        append(lesson.subject)
        if (lesson.room.isNotBlank()) append(", каб. ").append(lesson.room)
        if (lesson.teacher.isNotBlank()) append(", ").append(lesson.teacher)
        if (lesson.homework.isNotBlank()) append(", ДЗ: ").append(lesson.homework)
        if (lesson.grade.isNotBlank()) append(", оценка ").append(lesson.grade)
    }

    private fun luminance(color: Int): Int =
        (Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114) / 1000
}
