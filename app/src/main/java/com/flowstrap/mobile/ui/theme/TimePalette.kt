package com.flowstrap.mobile.ui.theme

import androidx.compose.ui.graphics.Color
import java.util.Calendar
import java.util.Locale
import kotlin.random.Random

/**
 * Exact port of Flowstrap Desktop's 6-period Monet Time Palette (`scripts/time-palette.js`).
 */
enum class TimePeriodShape {
    GEM,
    ARCH,
    FLOWER,
    CIRCLE,
    SUNNY,
    PUFFY_DIAMOND
}

data class TimeSeedColor(
    val periodId: String,
    val name: String,
    val hex: String
) {
    val color: Color
        get() = parseHexColor(hex)
}

data class TimePeriod(
    val id: String,
    val name: String,
    val range: String,
    val startHour: Int,
    val endHour: Int,
    val shape: TimePeriodShape,
    val colors: List<TimeSeedColor>
)

object TimePalette {
    val periods: List<TimePeriod> = listOf(
        TimePeriod(
            id = "deep-night",
            name = "夜深",
            range = "00:00–04:59",
            startHour = 0,
            endHour = 5,
            shape = TimePeriodShape.GEM,
            colors = listOf(
                TimeSeedColor("deep-night", "深海蓝", "#365E80"),
                TimeSeedColor("deep-night", "雾紫", "#705B8F"),
                TimeSeedColor("deep-night", "湖底青", "#386E70"),
                TimeSeedColor("deep-night", "石板蓝", "#536A8C"),
                TimeSeedColor("deep-night", "莓果灰", "#80586B")
            )
        ),
        TimePeriod(
            id = "first-light",
            name = "破晓",
            range = "05:00–08:59",
            startHour = 5,
            endHour = 9,
            shape = TimePeriodShape.ARCH,
            colors = listOf(
                TimeSeedColor("first-light", "晨雾蓝", "#587A98"),
                TimeSeedColor("first-light", "杏花粉", "#B56B78"),
                TimeSeedColor("first-light", "霞光橙", "#A96743"),
                TimeSeedColor("first-light", "薄暮紫", "#79699A"),
                TimeSeedColor("first-light", "雾松绿", "#587C78")
            )
        ),
        TimePeriod(
            id = "morning",
            name = "上午",
            range = "09:00–11:59",
            startHour = 9,
            endHour = 12,
            shape = TimePeriodShape.FLOWER,
            colors = listOf(
                TimeSeedColor("morning", "晴空蓝", "#397999"),
                TimeSeedColor("morning", "新叶绿", "#548053"),
                TimeSeedColor("morning", "浅紫藤", "#78699C"),
                TimeSeedColor("morning", "麦穗金", "#957344"),
                TimeSeedColor("morning", "石青", "#477A7A")
            )
        ),
        TimePeriod(
            id = "daylight",
            name = "日中",
            range = "12:00–15:59",
            startHour = 12,
            endHour = 16,
            shape = TimePeriodShape.CIRCLE,
            colors = listOf(
                TimeSeedColor("daylight", "晴海青", "#177C89"),
                TimeSeedColor("daylight", "远山蓝", "#506FA5"),
                TimeSeedColor("daylight", "叶脉绿", "#5F7D48"),
                TimeSeedColor("daylight", "山茶红", "#B65F59"),
                TimeSeedColor("daylight", "夏日紫", "#725FAC")
            )
        ),
        TimePeriod(
            id = "late-day",
            name = "暮色",
            range = "16:00–19:59",
            startHour = 16,
            endHour = 20,
            shape = TimePeriodShape.SUNNY,
            colors = listOf(
                TimeSeedColor("late-day", "夕照橘", "#B66D46"),
                TimeSeedColor("late-day", "石榴红", "#A65C68"),
                TimeSeedColor("late-day", "鸢尾紫", "#80659F"),
                TimeSeedColor("late-day", "苔原绿", "#68784E"),
                TimeSeedColor("late-day", "陶土棕", "#9B6B51")
            )
        ),
        TimePeriod(
            id = "evening",
            name = "入夜",
            range = "20:00–23:59",
            startHour = 20,
            endHour = 24,
            shape = TimePeriodShape.PUFFY_DIAMOND,
            colors = listOf(
                TimeSeedColor("evening", "星夜蓝", "#485D8A"),
                TimeSeedColor("evening", "松针绿", "#4D7165"),
                TimeSeedColor("evening", "夜幕紫", "#745F91"),
                TimeSeedColor("evening", "酒红", "#9E5867"),
                TimeSeedColor("evening", "雨夜青", "#477783")
            )
        )
    )

    val fixedPresets: List<Pair<String, String>> = listOf(
        "晴海青" to "#177C89",
        "星夜蓝" to "#485D8A",
        "夕照橘" to "#B66D46",
        "鸢尾紫" to "#80659F",
        "新叶绿" to "#548053",
        "杏花粉" to "#B56B78",
        "麦穗金" to "#957344",
        "酒红" to "#9E5867"
    )

    fun periodForHour(hourOfDay: Int): TimePeriod {
        val h = ((hourOfDay % 24) + 24) % 24
        return periods.firstOrNull { h in it.startHour until it.endHour } ?: periods.first()
    }

    fun currentPeriod(calendar: Calendar = Calendar.getInstance()): TimePeriod =
        periodForHour(calendar.get(Calendar.HOUR_OF_DAY))

    fun chooseColor(
        period: TimePeriod,
        previousHex: String? = null,
        random: Random = Random.Default
    ): TimeSeedColor {
        val pool = period.colors.filterNot { it.hex.equals(previousHex, ignoreCase = true) }
            .ifEmpty { period.colors }
        return pool[random.nextInt(pool.size)]
    }

    fun formatLocalClock(calendar: Calendar = Calendar.getInstance()): String {
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        return String.format(Locale.CHINA, "%02d:%02d", hour, minute)
    }
}

fun parseHexColor(hex: String, fallback: Color = Color(0xFF177C89)): Color {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6 && clean.length != 8) return fallback
    val parsed = clean.toLongOrNull(16) ?: return fallback
    return if (clean.length == 6) {
        Color(0xFF000000L or parsed)
    } else {
        Color(parsed)
    }
}
