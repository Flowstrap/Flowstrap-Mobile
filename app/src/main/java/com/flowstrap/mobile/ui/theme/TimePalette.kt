package com.flowstrap.mobile.ui.theme

import androidx.compose.ui.graphics.Color
import com.flowstrap.mobile.R
import com.flowstrap.mobile.i18n.AppStrings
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
    val periods: List<TimePeriod>
        get() = listOf(
        TimePeriod(
            id = "deep-night",
            name = AppStrings.get(R.string.theme_c3c67e, "夜深"),
            range = "00:00–04:59",
            startHour = 0,
            endHour = 5,
            shape = TimePeriodShape.GEM,
            colors = listOf(
                TimeSeedColor("deep-night", AppStrings.get(R.string.theme_694859, "深海蓝"), "#365E80"),
                TimeSeedColor("deep-night", AppStrings.get(R.string.theme_3f2eb3, "雾紫"), "#705B8F"),
                TimeSeedColor("deep-night", AppStrings.get(R.string.theme_fdfb58, "湖底青"), "#386E70"),
                TimeSeedColor("deep-night", AppStrings.get(R.string.theme_d966b9, "石板蓝"), "#536A8C"),
                TimeSeedColor("deep-night", AppStrings.get(R.string.theme_ec3ee5, "莓果灰"), "#80586B")
            )
        ),
        TimePeriod(
            id = "first-light",
            name = AppStrings.get(R.string.theme_a26dcf, "破晓"),
            range = "05:00–08:59",
            startHour = 5,
            endHour = 9,
            shape = TimePeriodShape.ARCH,
            colors = listOf(
                TimeSeedColor("first-light", AppStrings.get(R.string.theme_310ae6, "晨雾蓝"), "#587A98"),
                TimeSeedColor("first-light", AppStrings.get(R.string.theme_d477f4, "杏花粉"), "#B56B78"),
                TimeSeedColor("first-light", AppStrings.get(R.string.theme_e17b5d, "霞光橙"), "#A96743"),
                TimeSeedColor("first-light", AppStrings.get(R.string.theme_e3f201, "薄暮紫"), "#79699A"),
                TimeSeedColor("first-light", AppStrings.get(R.string.theme_ecae3e, "雾松绿"), "#587C78")
            )
        ),
        TimePeriod(
            id = "morning",
            name = AppStrings.get(R.string.theme_e214ee, "上午"),
            range = "09:00–11:59",
            startHour = 9,
            endHour = 12,
            shape = TimePeriodShape.FLOWER,
            colors = listOf(
                TimeSeedColor("morning", AppStrings.get(R.string.theme_5e56ce, "晴空蓝"), "#397999"),
                TimeSeedColor("morning", AppStrings.get(R.string.theme_fe77f5, "新叶绿"), "#548053"),
                TimeSeedColor("morning", AppStrings.get(R.string.theme_79ffa3, "浅紫藤"), "#78699C"),
                TimeSeedColor("morning", AppStrings.get(R.string.theme_cbef59, "麦穗金"), "#957344"),
                TimeSeedColor("morning", AppStrings.get(R.string.theme_d73fc6, "石青"), "#477A7A")
            )
        ),
        TimePeriod(
            id = "daylight",
            name = AppStrings.get(R.string.theme_f04c2c, "日中"),
            range = "12:00–15:59",
            startHour = 12,
            endHour = 16,
            shape = TimePeriodShape.CIRCLE,
            colors = listOf(
                TimeSeedColor("daylight", AppStrings.get(R.string.theme_17340a, "晴海青"), "#177C89"),
                TimeSeedColor("daylight", AppStrings.get(R.string.theme_2ce031, "远山蓝"), "#506FA5"),
                TimeSeedColor("daylight", AppStrings.get(R.string.theme_2c85d7, "叶脉绿"), "#5F7D48"),
                TimeSeedColor("daylight", AppStrings.get(R.string.theme_151152, "山茶红"), "#B65F59"),
                TimeSeedColor("daylight", AppStrings.get(R.string.theme_0b6e4d, "夏日紫"), "#725FAC")
            )
        ),
        TimePeriod(
            id = "late-day",
            name = AppStrings.get(R.string.theme_7a5b30, "暮色"),
            range = "16:00–19:59",
            startHour = 16,
            endHour = 20,
            shape = TimePeriodShape.SUNNY,
            colors = listOf(
                TimeSeedColor("late-day", AppStrings.get(R.string.theme_6270ca, "夕照橘"), "#B66D46"),
                TimeSeedColor("late-day", AppStrings.get(R.string.theme_f0b33e, "石榴红"), "#A65C68"),
                TimeSeedColor("late-day", AppStrings.get(R.string.theme_e70417, "鸢尾紫"), "#80659F"),
                TimeSeedColor("late-day", AppStrings.get(R.string.theme_42a24f, "苔原绿"), "#68784E"),
                TimeSeedColor("late-day", AppStrings.get(R.string.theme_954b52, "陶土棕"), "#9B6B51")
            )
        ),
        TimePeriod(
            id = "evening",
            name = AppStrings.get(R.string.theme_136d2a, "入夜"),
            range = "20:00–23:59",
            startHour = 20,
            endHour = 24,
            shape = TimePeriodShape.PUFFY_DIAMOND,
            colors = listOf(
                TimeSeedColor("evening", AppStrings.get(R.string.theme_361531, "星夜蓝"), "#485D8A"),
                TimeSeedColor("evening", AppStrings.get(R.string.theme_c402af, "松针绿"), "#4D7165"),
                TimeSeedColor("evening", AppStrings.get(R.string.theme_a864f9, "夜幕紫"), "#745F91"),
                TimeSeedColor("evening", AppStrings.get(R.string.theme_9d4c41, "酒红"), "#9E5867"),
                TimeSeedColor("evening", AppStrings.get(R.string.theme_0b7969, "雨夜青"), "#477783")
            )
        )
    )

    val fixedPresets: List<Pair<String, String>>
        get() = listOf(
        AppStrings.get(R.string.theme_17340a, "晴海青") to "#177C89",
        AppStrings.get(R.string.theme_361531, "星夜蓝") to "#485D8A",
        AppStrings.get(R.string.theme_6270ca, "夕照橘") to "#B66D46",
        AppStrings.get(R.string.theme_e70417, "鸢尾紫") to "#80659F",
        AppStrings.get(R.string.theme_fe77f5, "新叶绿") to "#548053",
        AppStrings.get(R.string.theme_d477f4, "杏花粉") to "#B56B78",
        AppStrings.get(R.string.theme_cbef59, "麦穗金") to "#957344",
        AppStrings.get(R.string.theme_9d4c41, "酒红") to "#9E5867"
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
