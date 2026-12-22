package com.flowstrap.mobile

import com.flowstrap.mobile.ui.theme.TimePalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TimePaletteTest {

    @Test
    fun `periodForHour maps all 6 hour ranges accurately`() {
        assertEquals("deep-night", TimePalette.periodForHour(0).id)
        assertEquals("deep-night", TimePalette.periodForHour(4).id)

        assertEquals("first-light", TimePalette.periodForHour(5).id)
        assertEquals("first-light", TimePalette.periodForHour(8).id)

        assertEquals("morning", TimePalette.periodForHour(9).id)
        assertEquals("morning", TimePalette.periodForHour(11).id)

        assertEquals("daylight", TimePalette.periodForHour(12).id)
        assertEquals("daylight", TimePalette.periodForHour(15).id)

        assertEquals("late-day", TimePalette.periodForHour(16).id)
        assertEquals("late-day", TimePalette.periodForHour(19).id)

        assertEquals("evening", TimePalette.periodForHour(20).id)
        assertEquals("evening", TimePalette.periodForHour(23).id)
    }

    @Test
    fun `palette contains 6 periods and 30 total colors`() {
        assertEquals(6, TimePalette.periods.size)
        val allColors = TimePalette.periods.flatMap { it.colors }
        assertEquals(30, allColors.size)
        TimePalette.periods.forEach { period ->
            assertEquals("Period ${period.id} should have 5 colors", 5, period.colors.size)
        }
    }

    @Test
    fun `chooseColor never repeats previousHex when alternatives exist`() {
        val rng = Random(42)
        TimePalette.periods.forEach { period ->
            period.colors.forEach { previous ->
                repeat(20) {
                    val chosen = TimePalette.chooseColor(
                        period = period,
                        previousHex = previous.hex,
                        random = rng
                    )
                    assertNotEquals(
                        "Expected a different color than ${previous.hex} in ${period.id}",
                        previous.hex.lowercase(),
                        chosen.hex.lowercase()
                    )
                    assertTrue(period.colors.contains(chosen))
                }
            }
        }
    }
}
