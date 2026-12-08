package dev.dumpit.anupam

import dev.dumpit.anupam.util.GreetingClock
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class GreetingClockTest {

    private val clock = GreetingClock()
    private val zone = ZoneId.of("UTC")

    @Test
    fun greetingMatchesTimeOfDay() {
        assertEquals("Good morning", clock.currentGreeting(ZonedDateTime.of(2026, 12, 6, 8, 0, 0, 0, zone)))
        assertEquals("Good afternoon", clock.currentGreeting(ZonedDateTime.of(2026, 12, 6, 14, 0, 0, 0, zone)))
        assertEquals("Good evening", clock.currentGreeting(ZonedDateTime.of(2026, 12, 6, 19, 0, 0, 0, zone)))
        assertEquals("Late night capture", clock.currentGreeting(ZonedDateTime.of(2026, 12, 6, 23, 30, 0, 0, zone)))
    }
}
