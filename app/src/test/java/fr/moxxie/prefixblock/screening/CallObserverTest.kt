package fr.moxxie.prefixblock.screening

import fr.moxxie.prefixblock.data.detection.FakeDetectionRepository
import fr.moxxie.prefixblock.data.detection.FakeSettingsRepository
import fr.moxxie.prefixblock.rules.NormalizedNumber
import fr.moxxie.prefixblock.rules.Rule
import fr.moxxie.prefixblock.rules.RuleList
import fr.moxxie.prefixblock.rules.RuleType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class CallObserverTest {

    private val detection = FakeDetectionRepository()
    private val settings = FakeSettingsRepository()
    private val clock = Clock.fixed(Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC)
    private val observer = CallObserver(detection, settings, clock)

    private val uk = NormalizedNumber("+447911123456", "+447911123456", 44)
    private val jamaica = NormalizedNumber("+18762345678", "+18762345678", 1)
    private val nanp = Rule(id = 8, list = RuleList.WHITELIST, type = RuleType.PREFIX, pattern = "+1")

    @Test
    fun `unknown call that rang is noted with its date`() = runTest {
        observer.onVerdict(ScreeningVerdict.Allow(AllowReason.NO_MATCH, number = uk))
        val call = detection.calls.value.single()
        assertEquals("+447911123456", call.number)
        assertEquals(44, call.countryCode)
        assertEquals(clock.millis(), call.timestamp)
    }

    @Test
    fun `call let through by a whitelisted prefix is still observed`() = runTest {
        // +1 est autorisé par défaut : une campagne depuis la Jamaïque (+1 876) doit rester visible.
        observer.onVerdict(ScreeningVerdict.Allow(AllowReason.WHITELISTED, rule = nanp, number = jamaica))
        assertEquals(1, detection.calls.value.size)
    }

    @Test
    fun `explicitly trusted number is never observed`() = runTest {
        val trusted = Rule(id = 9, list = RuleList.WHITELIST, type = RuleType.NUMBER, pattern = "+447911123456")
        observer.onVerdict(ScreeningVerdict.Allow(AllowReason.WHITELISTED, rule = trusted, number = uk))
        assertTrue(detection.calls.value.isEmpty())
    }

    @Test
    fun `nothing is noted when observation is off`() = runTest {
        settings.observationEnabled.value = false
        observer.onVerdict(ScreeningVerdict.Allow(AllowReason.NO_MATCH, number = uk))
        assertTrue(detection.calls.value.isEmpty())
    }

    @Test
    fun `blocked, hidden, outgoing or failed calls are not observed`() = runTest {
        val inmarsat = Rule(id = 1, list = RuleList.BLACKLIST, type = RuleType.PREFIX, pattern = "+870")
        observer.onVerdict(ScreeningVerdict.Block(NormalizedNumber("+870773111632", "+870773111632", 870), inmarsat))
        observer.onVerdict(ScreeningVerdict.Allow(AllowReason.NO_NUMBER))
        observer.onVerdict(ScreeningVerdict.Allow(AllowReason.NOT_INCOMING, number = uk))
        observer.onVerdict(ScreeningVerdict.Allow(AllowReason.TIMEOUT))
        observer.onVerdict(ScreeningVerdict.Allow(AllowReason.ERROR))
        assertTrue(detection.calls.value.isEmpty())
    }
}
