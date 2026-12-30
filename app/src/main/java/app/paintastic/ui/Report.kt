package app.paintastic.ui

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import app.paintastic.R
import app.paintastic.data.Analysis
import app.paintastic.data.Meal
import app.paintastic.data.PainEntry
import app.paintastic.data.PartOfDay
import app.paintastic.data.Period
import app.paintastic.data.Strength
import app.paintastic.data.Symptom
import app.paintastic.data.countPerDay
import java.io.OutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** A4 i punkter. */
const val PAGE_WIDTH = 595
const val PAGE_HEIGHT = 842

private const val MARGIN = 40f
private const val RIGHT = PAGE_WIDTH - MARGIN
private const val BOTTOM = PAGE_HEIGHT - 56f
private const val INK = 0xFF2B1A22.toInt()
private const val MUTED = 0xFF6B5560.toInt()
private const val ACCENT = 0xFF993560.toInt()
private const val LINE = 0xFFD9C7CF.toInt()

/** Rapporten på papir: alltid svart på hvitt, uansett tema. Inneholder bare det som er gitt i [entries]. */
class Report(
    private val entries: List<PainEntry>,
    private val analysis: Analysis,
    private val today: LocalDate,
    /** Plagene som er i bruk, med navn og farge. */
    private val symptoms: Map<Symptom, Pair<String, Int>>,
    private val notes: Boolean,
    private val res: Resources,
    private val locale: Locale,
) {
    private lateinit var canvas: Canvas
    private lateinit var newPage: () -> Canvas
    private var page = 0
    private var y = 0f

    private fun paint(size: Float, color: Int = INK, style: Int = Typeface.NORMAL) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create(Typeface.DEFAULT, style)
    }

    private val body = paint(10f)
    private val bold = paint(10f, style = Typeface.BOLD)
    private val small = paint(8.5f, MUTED)
    private val heading = paint(12f, ACCENT, Typeface.BOLD)
    private val italic = paint(9.5f, MUTED, Typeface.ITALIC)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    fun writePdf(out: OutputStream) {
        val doc = PdfDocument()
        var current: PdfDocument.Page? = null
        draw {
            current?.let(doc::finishPage)
            doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, page + 1).create()).also { current = it }.canvas
        }
        current?.let(doc::finishPage)
        doc.writeTo(out)
        doc.close()
    }

    /** Tegner hele rapporten. [newPage] kalles for hver side og gir lerretet den skal tegnes på. */
    fun draw(newPage: () -> Canvas) {
        this.newPage = newPage
        page = 0
        nextPage()
        header()
        summary()
        symptomTable()
        chart()
        patterns()
        strengthAndMedicine()
        list()
    }

    private fun nextPage() {
        canvas = newPage()
        page++
        y = MARGIN
        canvas.drawText(res.getString(R.string.report_footer), MARGIN, PAGE_HEIGHT - 28f, small)
        right(res.getString(R.string.report_page, page), RIGHT, PAGE_HEIGHT - 28f, small)
    }

    private fun ensure(height: Float): Boolean {
        if (y + height <= BOTTOM) return false
        nextPage()
        return true
    }

    private fun right(text: String, x: Float, y: Float, p: TextPaint) = canvas.drawText(text, x - p.measureText(text), y, p)

    private fun wrap(text: String, width: Float, p: TextPaint): List<String> {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, p, width.toInt()).build()
        return (0 until layout.lineCount).map { text.substring(layout.getLineStart(it), layout.getLineEnd(it)).trimEnd() }
    }

    private fun title(text: String, room: Float) {
        ensure(room + 34f)
        y += 26f
        canvas.drawText(text, MARGIN, y, heading)
        y += 6f
    }

    private fun header() {
        y += 18f
        canvas.drawText(res.getString(R.string.report_heading), MARGIN, y, paint(20f, ACCENT, Typeface.BOLD))
        right(res.getString(R.string.report_made, today.fullText(locale)), RIGHT, y, small)
        y += 18f
        canvas.drawText(res.getString(R.string.report_period, analysis.from.fullText(locale), today.fullText(locale)), MARGIN, y, paint(12f))
    }

    private fun summary() {
        // Oppfordringen om å oppgi måltid oftere er til brukeren, ikke til den som leser rapporten
        val lines = findings(analysis, res, locale, advice = false).toMutableList()
        analysis.averageDuration?.let { lines += "${res.getString(R.string.fact_duration)}: ${it.text(res)}." }
        lines += "${res.getString(R.string.fact_break)}: ${res.getQuantityString(R.plurals.days, analysis.longestBreak, analysis.longestBreak)}."
        title(res.getString(R.string.analysis_summary), 30f)
        lines.flatMap { wrap(it, RIGHT - MARGIN, body) }.forEach { line ->
            ensure(14f)
            y += 14f
            canvas.drawText(line, MARGIN, y, body)
        }
    }

    private fun symptomTable() {
        title(res.getString(R.string.report_symptoms), 40f)
        y += 12f
        val columns = listOf(RIGHT - 170f, RIGHT - 85f, RIGHT)
        listOf(R.string.report_days, R.string.report_before, R.string.report_after).forEachIndexed { i, s -> right(res.getString(s), columns[i], y, small) }
        symptoms.forEach { (s, look) ->
            val meals = analysis.mealBySymptom.getValue(s)
            val days = entries.filter { s in it.symptoms }.distinctBy { it.date }.size
            ensure(16f)
            y += 16f
            swatch(MARGIN, look.second)
            canvas.drawText(look.first, MARGIN + 14f, y, body)
            listOf(days, meals[Meal.BEFORE] ?: 0, meals[Meal.AFTER] ?: 0).forEachIndexed { i, n -> right("$n", columns[i], y, bold) }
        }
    }

    private fun swatch(x: Float, color: Int) {
        fill.color = color
        canvas.drawRect(x, y - 8f, x + 8f, y, fill)
    }

    private class Bucket(val label: String, val parts: List<Pair<Int, Int>>) {
        val total = parts.sumOf { it.first }
    }

    /** Per dag for en kort periode, ellers dager med vondt per uke eller måned, så søylene ikke blir for tynne. */
    private fun chart() {
        val span = ChronoUnit.DAYS.between(analysis.from, today) + 1
        val pain = entries.filterNot { it.onlyMedicine }.map { it.date }.distinct()
        fun steps(first: LocalDate, next: (LocalDate) -> LocalDate) = generateSequence(first, next).takeWhile { it <= today }.map { from ->
            val to = next(from)
            from to listOf(pain.count { it >= from && it < to } to ACCENT)
        }.toList()
        val (caption, buckets) = when {
            span <= 31 -> R.string.report_per_day to countPerDay(entries, Period(analysis.from, today)).map { d ->
                Bucket(d.date.shortText(locale), symptoms.map { (s, look) -> (d.counts[s] ?: 0) to look.second })
            }
            span <= 26 * 7 -> R.string.report_per_week to
                steps(analysis.from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) { it.plusWeeks(1) }
                    .map { (d, parts) -> Bucket(d.shortText(locale), parts) }
            else -> R.string.report_per_month to
                steps(analysis.from.withDayOfMonth(1)) { it.plusMonths(1) }
                    .map { (d, parts) -> Bucket(d.month.getDisplayName(TextStyle.SHORT, locale).trimEnd('.') + " " + d.year % 100, parts) }
        }
        val height = 110f
        title(res.getString(caption), height + 30f)
        val top = y + 12f
        val bottom = top + height
        val left = MARGIN + 20f
        val step = maxOf(1, (buckets.maxOf { it.total } + 3) / 4)
        val unit = height / (step * 4)
        for (i in 0..4) {
            val at = bottom - i * step * unit
            fill.color = LINE
            canvas.drawRect(left, at - 0.25f, RIGHT, at + 0.25f, fill)
            right("${i * step}", left - 5f, at + 3f, small)
        }
        val slot = (RIGHT - left) / buckets.size
        val bar = minOf(18f, slot * 0.7f)
        val every = maxOf(1, Math.ceil(44.0 / slot).toInt())
        buckets.forEachIndexed { i, b ->
            val center = left + (i + 0.5f) * slot
            var at = bottom
            b.parts.filter { it.first > 0 }.forEachIndexed { n, (count, color) ->
                fill.color = color
                canvas.drawRect(center - bar / 2, at - count * unit, center + bar / 2, at - if (n == 0) 0f else 1f, fill)
                at -= count * unit
            }
            if (i % every == 0) {
                val x = (center - small.measureText(b.label) / 2).coerceIn(MARGIN, RIGHT - small.measureText(b.label))
                canvas.drawText(b.label, x, bottom + 12f, small)
            }
        }
        y = bottom + 14f
    }

    private fun patterns() {
        title(res.getString(R.string.analysis_meal), 130f)
        val top = y
        val middle = (MARGIN + RIGHT) / 2
        // Høyre kolonne: ukedager
        canvas.drawText(res.getString(R.string.analysis_weekday), middle + 12f, y - 6f, heading)
        bars(middle + 12f, RIGHT, res.getString(R.string.analysis_unit_days), analysis.painDaysByWeekday.map { (d, n) -> d.getDisplayName(TextStyle.FULL, locale).capitalized(locale) to n })
        val weekdaysEnd = y
        y = top
        bars(
            MARGIN, middle - 12f, res.getString(R.string.analysis_unit_entries),
            Meal.entries.map { res.getString(it.label) to (analysis.byMeal[it] ?: 0) } + (res.getString(R.string.meal_unknown) to (analysis.byMeal[null] ?: 0)),
        )
        y += 20f
        canvas.drawText(res.getString(R.string.analysis_part), MARGIN, y, heading)
        y += 4f
        bars(MARGIN, middle - 12f, null, PartOfDay.entries.map { res.getString(it.label) to (analysis.byPart[it] ?: 0) })
        y = maxOf(y, weekdaysEnd)
    }

    private fun strengthAndMedicine() {
        val unknown = res.getString(R.string.meal_unknown)
        if (analysis.strengthGiven > 0) {
            title(res.getString(R.string.strength_title), 70f)
            bars(MARGIN, (MARGIN + RIGHT) / 2 - 12f, res.getString(R.string.analysis_unit_entries), Strength.entries.map { res.getString(it.label) to (analysis.byStrength[it] ?: 0) } + (unknown to (analysis.byStrength[null] ?: 0)))
        }
        if (analysis.medicines.isNotEmpty()) {
            title(res.getString(R.string.medicine_title), 30f)
            analysis.medicines.forEach { m ->
                ensure(14f)
                y += 14f
                canvas.drawText(m.name, MARGIN, y, body)
                right(m.text(res), RIGHT, y, body)
            }
        }
    }

    private fun bars(left: Float, right: Float, unit: String?, rows: List<Pair<String, Int>>) {
        if (unit != null) {
            y += 9f
            canvas.drawText(unit, left, y, small)
        }
        val max = maxOf(1, rows.maxOf { it.second })
        val start = left + 72f
        rows.forEach { (label, n) ->
            y += 14f
            canvas.drawText(label, left, y, body)
            fill.color = ACCENT
            if (n > 0) canvas.drawRect(start, y - 8f, start + (right - 24f - start) * n / max, y, fill)
            right("$n", right, y, body)
        }
    }

    private val timeX = MARGIN + 92f
    private val symptomX = timeX + 82f
    private val mealX = RIGHT - 70f
    private val strengthX = mealX - 56f

    private fun listHeader() {
        y += 12f
        for ((s, x) in listOf(R.string.report_date to MARGIN, R.string.report_time to timeX, R.string.report_symptoms to symptomX, R.string.strength_title to strengthX, R.string.report_meal to mealX)) {
            canvas.drawText(res.getString(s), x, y, small)
        }
        y += 4f
    }

    private fun list() {
        title(res.getString(R.string.report_entries), 60f)
        listHeader()
        entries.sortedWith(compareBy({ it.date }, { it.start })).forEach { e ->
            val names = wrap(if (e.onlyMedicine) res.getString(R.string.no_pain) else e.symptoms.sorted().mapNotNull { symptoms[it]?.first }.joinToString(), strengthX - symptomX - 8f, body)
            if (ensure(names.size * 13f + 8f)) listHeader()
            fill.color = LINE
            canvas.drawRect(MARGIN, y, RIGHT, y + 0.5f, fill)
            y += 13f
            canvas.drawText(e.date.fullText(locale), MARGIN, y, body)
            canvas.drawText(e.timeText(), timeX, y, body)
            e.strength?.let { canvas.drawText(res.getString(it.label), strengthX, y, body) }
            e.meal?.let { canvas.drawText(res.getString(it.label), mealX, y, body) }
            names.forEachIndexed { i, line ->
                if (i > 0) y += 13f
                canvas.drawText(line, symptomX, y, body)
            }
            e.medicineText(res)?.let { text ->
                wrap(text, RIGHT - timeX, small).forEach { line ->
                    if (ensure(13f)) listHeader()
                    y += 13f
                    canvas.drawText(line, timeX, y, small)
                }
            }
            if (notes && e.note.isNotEmpty()) {
                // Linje for linje, så også et langt notat kan fortsette på neste side
                wrap(e.note, RIGHT - timeX, italic).forEach { line ->
                    if (ensure(13f)) listHeader()
                    y += 13f
                    canvas.drawText(line, timeX, y, italic)
                }
            }
            y += 5f
        }
    }
}
