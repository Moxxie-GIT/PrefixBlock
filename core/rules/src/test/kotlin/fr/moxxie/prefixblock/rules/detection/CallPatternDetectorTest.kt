package fr.moxxie.prefixblock.rules.detection

import fr.moxxie.prefixblock.rules.RuleType
import fr.moxxie.prefixblock.rules.detection.Sensitivity.CAUTIOUS
import fr.moxxie.prefixblock.rules.detection.Sensitivity.NORMAL
import fr.moxxie.prefixblock.rules.detection.Sensitivity.SENSITIVE
import fr.moxxie.prefixblock.rules.detection.SignalType.NUMBER_SEQUENCE
import fr.moxxie.prefixblock.rules.detection.SignalType.REPEATED_NUMBER
import fr.moxxie.prefixblock.rules.detection.SignalType.ZONE_BURST
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CallPatternDetectorTest {

    private val detector = CallPatternDetector()
    private val hour = 60L * 60 * 1000
    private val now = 1_000L * 24 * hour
    private val guadeloupe = 590

    private fun call(number: String, countryCode: Int?, hoursAgo: Long = 1) =
        ObservedCall(number, countryCode, now - hoursAgo * hour)

    private fun detect(vararg calls: ObservedCall, sensitivity: Sensitivity = NORMAL) =
        detector.detect(calls.toList(), now, sensitivity, homeCountryCode = guadeloupe)

    @Test
    fun `no calls means no alert`() {
        assertTrue(detect().isEmpty())
    }

    @Test
    fun `same number calling three times in a week is reported`() {
        val signals = detect(
            call("+447911123456", 44, hoursAgo = 100),
            call("+447911123456", 44, hoursAgo = 50),
            call("+447911123456", 44, hoursAgo = 2),
        )
        val signal = signals.single()
        assertEquals(REPEATED_NUMBER, signal.type)
        assertEquals("+447911123456", signal.pattern)
        assertEquals(RuleType.NUMBER, signal.suggestedRuleType)
        assertEquals(3, signal.callCount)
        assertEquals(now - 100 * hour, signal.firstCallAt)
        assertEquals(now - 2 * hour, signal.lastCallAt)
    }

    @Test
    fun `thresholds follow the sensitivity`() {
        val twice = arrayOf(call("+447911123456", 44), call("+447911123456", 44))
        assertTrue(detect(*twice, sensitivity = NORMAL).isEmpty())
        assertEquals(REPEATED_NUMBER, detect(*twice, sensitivity = SENSITIVE).single().type)

        val thrice = twice + call("+447911123456", 44)
        assertTrue(detect(*thrice, sensitivity = CAUTIOUS).isEmpty())
    }

    @Test
    fun `calls older than a week are forgotten`() {
        assertTrue(
            detect(
                call("+447911123456", 44, hoursAgo = 7 * 24 + 1),
                call("+447911123456", 44, hoursAgo = 7 * 24 + 2),
                call("+447911123456", 44, hoursAgo = 1),
            ).isEmpty(),
        )
    }

    @Test
    fun `unresolved numbers never lead to a proposal`() {
        assertTrue(detect(call("12345", null), call("12345", null), call("12345", null)).isEmpty())
    }

    @Test
    fun `close numbers from the same block are a sequence with a precise prefix`() {
        val signal = detect(
            call("+447700900123", 44, hoursAgo = 3),
            call("+447700900456", 44, hoursAgo = 2),
            call("+447700900789", 44, hoursAgo = 1),
        ).single()
        assertEquals(NUMBER_SEQUENCE, signal.type)
        assertEquals("+447700900", signal.pattern)
        assertEquals(RuleType.PREFIX, signal.suggestedRuleType)
        assertEquals(listOf("+447700900789", "+447700900456", "+447700900123"), signal.numbers)
    }

    @Test
    fun `sequence prefix is as precise as the numbers allow`() {
        val signal = detect(
            call("+2348031234561", 234),
            call("+2348031234565", 234),
            call("+2348031234569", 234),
        ).single()
        assertEquals("+234803123456", signal.pattern)
    }

    @Test
    fun `numbers from different blocks are not a sequence`() {
        assertTrue(
            detect(
                call("+447700900123", 44),
                call("+447700901123", 44),
                call("+447700902123", 44),
            ).isEmpty(),
        )
    }

    @Test
    fun `many different numbers from one foreign origin are a burst`() {
        val signal = detect(
            call("+447700100001", 44),
            call("+447800200002", 44),
            call("+447900300003", 44),
            call("+447400400004", 44),
            call("+447500500005", 44),
        ).single()
        assertEquals(ZONE_BURST, signal.type)
        assertEquals("+44", signal.pattern)
        assertEquals(5, signal.numbers.size)
    }

    @Test
    fun `north american burst is grouped by area code, not by the whole +1`() {
        val jamaica = (1..5).map { call("+1876${it}55012$it", 1) }
        val newYork = call("+12125550123", 1)
        val signal = detect(*(jamaica + newYork).toTypedArray()).single()
        assertEquals("+1876", signal.pattern)
        assertEquals(5, signal.numbers.size)
    }

    @Test
    fun `local unknown callers never make a burst`() {
        val locals = (1..9).map { call("+59069012${it}45$it", guadeloupe) }
        assertTrue(detect(*locals.toTypedArray()).isEmpty())
    }

    @Test
    fun `sequence hides the burst it explains`() {
        val signals = detect(*(1..5).map { call("+44770090012$it", 44) }.toTypedArray())
        assertEquals(listOf(NUMBER_SEQUENCE), signals.map { it.type })
    }

    @Test
    fun `alerts are listed from the most recent`() {
        val signals = detect(
            call("+447911123456", 44, hoursAgo = 30), call("+447911123456", 44, hoursAgo = 29),
            call("+447911123456", 44, hoursAgo = 28),
            call("+33612345678", 33, hoursAgo = 3), call("+33612345678", 33, hoursAgo = 2),
            call("+33612345678", 33, hoursAgo = 1),
        )
        assertEquals(listOf("+33612345678", "+447911123456"), signals.map { it.pattern })
    }

    @Test
    fun `alert key is stable`() {
        val signal = detect(call("+447911123456", 44), call("+447911123456", 44), call("+447911123456", 44)).single()
        assertEquals("REPEATED_NUMBER:+447911123456", signal.key)
    }
}
