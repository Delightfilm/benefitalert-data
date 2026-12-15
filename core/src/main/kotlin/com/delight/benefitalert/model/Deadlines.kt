package com.delight.benefitalert.model

import java.time.DateTimeException
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 신청 기한 원문에서 마감일을 읽고, 오늘 기준으로 남은 날을 계산합니다. */
object Deadlines {

    // 2026.03.31 / 2026-3-31 / 2026/03/31 / 2026년 3월 31일
    private val SEPARATED = Regex("""(20\d{2})\s*[.\-/년]\s*(\d{1,2})\s*[.\-/월]\s*(\d{1,2})""")

    // 20260331
    private val COMPACT = Regex("""(?<!\d)(20\d{2})(\d{2})(\d{2})(?!\d)""")

    /** 날짜 바로 뒤에 붙는 군더더기: "일", 마침표, "(화)" 같은 요일. */
    private const val TAIL = """\s*일?\s*\.?\s*(?:\([^)]{1,3}\))?\s*"""

    /** 시작일 뒤에 연도 없이 적힌 끝 날짜. "2026. 2. 2.~11. 30." 의 "11. 30". */
    private val PARTIAL_END = Regex("""^$TAIL[~∼]\s*(\d{1,2})\s*[.월/]\s*(\d{1,2})(?!\d)""")

    /** 날짜 뒤에 이 말이 오면 그 날짜가 끝입니다. */
    private val END_WORD = Regex("""^$TAIL(까지|마감)""")

    /** 날짜 둘 사이가 이것뿐이면 "시작-끝"입니다. */
    private val DASH_BETWEEN = Regex("""^$TAIL[-–—]\s*$""")

    /** 읽어 낸 날짜 말고 남은 글에 월·일처럼 보이는 것이 또 있는지. */
    private val LOOSE_MONTH_DAY = Regex("""(?<!\d)\d{1,2}\s*[.월/]\s*\d{1,2}(?!\d)""")

    /**
     * 이 말이 들어 있으면 적힌 날짜가 신청 마감이 아닙니다.
     * 실제 목록의 "사유가 발생한 날로부터 5년 이내(2012. 7. 1. 이후 …)", "보장기간 : 2025. 1. 1. ~ 2025. 12. 31." 같은 글 때문입니다.
     */
    private val NOT_A_DEADLINE = listOf("이내", "보장기간", "사고")

    private class Found(val date: LocalDate, val start: Int, val end: Int)

    /**
     * 원문에서 마감일을 읽습니다. 읽은 날짜가 지나면 그 사업은 목록에서 빠지므로,
     * 끝 날짜라고 분명히 적힌 것만 받아들이고 조금이라도 애매하면 null 을 돌려줍니다.
     *
     * 끝 날짜로 보는 것: "~" 나 "부터" 뒤에 오는 날짜, "까지"·"마감" 앞의 날짜, "시작-끝" 의 끝,
     * 시작일 뒤에 연도 없이 적힌 날짜("2026. 2. 2.~11. 30.").
     * 접수 기간이 여러 번이면 가장 늦은 끝 날짜를 돌려줍니다.
     */
    fun parse(text: String): LocalDate? {
        if (text.isBlank()) return null
        if (NOT_A_DEADLINE.any { it in text }) return null

        val found = (SEPARATED.findAll(text) + COMPACT.findAll(text))
            .mapNotNull { m ->
                val (y, mo, d) = m.destructured
                toDate(y.toInt(), mo.toInt(), d.toInt())?.let { Found(it, m.range.first, m.range.last + 1) }
            }
            .sortedBy { it.start }
            .toList()
        if (found.isEmpty()) return null

        val ends = ArrayList<LocalDate>()
        val leftover = StringBuilder(text)
        fun consume(from: Int, until: Int) {
            for (i in from until until) leftover.setCharAt(i, ' ')
        }

        found.forEachIndexed { i, f ->
            consume(f.start, f.end)
            val before = text.substring(0, f.start).trimEnd()
            val after = text.substring(f.end)
            val afterDash = i > 0 && DASH_BETWEEN.matches(text.substring(found[i - 1].end, f.start))
            val afterRangeMark = before.endsWith("~") || before.endsWith("∼") || before.endsWith("부터") || afterDash
            if (afterRangeMark || END_WORD.containsMatchIn(after)) {
                // 끝이 바로 앞 날짜(시작)보다 이르면 잘못 적힌 글입니다("2026.01.15.~2025.12.15.").
                if (afterRangeMark && i > 0 && f.date.isBefore(found[i - 1].date)) return null
                ends.add(f.date)
            }

            val partial = PARTIAL_END.find(after) ?: return@forEachIndexed
            val (mo, d) = partial.destructured
            // 끝 날짜가 시작일보다 앞이면 해를 넘긴 것입니다("2025.12.17~1.9").
            val sameYear = toDate(f.date.year, mo.toInt(), d.toInt()) ?: return null
            val end = if (sameYear.isBefore(f.date)) toDate(f.date.year + 1, mo.toInt(), d.toInt()) ?: return null else sameYear
            ends.add(end)
            consume(f.end, f.end + partial.range.last + 1)
        }

        // 읽지 못한 날짜가 남아 있으면("…~3.20., 9.1.~9.23.") 어느 것이 마지막인지 알 수 없습니다.
        if (LOOSE_MONTH_DAY.containsMatchIn(leftover)) return null
        return ends.maxOrNull()
    }

    private fun toDate(y: Int, m: Int, d: Int): LocalDate? = try {
        LocalDate.of(y, m, d)
    } catch (e: DateTimeException) {
        null
    }

    /** 마감까지 남은 날. 오늘이 마감이면 0, 지났으면 음수. 마감일이 없으면 null. */
    fun daysLeft(deadline: LocalDate?, today: LocalDate): Long? =
        deadline?.let { ChronoUnit.DAYS.between(today, it) }

    /** 목록의 배지에 쓰는 짧은 글. */
    fun badge(deadline: LocalDate?, today: LocalDate): String {
        val days = daysLeft(deadline, today) ?: return "상시·공고 확인"
        return when {
            days < 0 -> "마감"
            days == 0L -> "오늘 마감"
            else -> "D-$days"
        }
    }
}
