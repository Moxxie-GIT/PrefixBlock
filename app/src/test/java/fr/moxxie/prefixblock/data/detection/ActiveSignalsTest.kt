package fr.moxxie.prefixblock.data.detection

import fr.moxxie.prefixblock.data.db.RuleEntity
import fr.moxxie.prefixblock.data.rules.FakeRuleDao
import fr.moxxie.prefixblock.data.rules.RoomRuleRepository
import fr.moxxie.prefixblock.data.rules.RuleDraft
import fr.moxxie.prefixblock.rules.DefaultRules
import fr.moxxie.prefixblock.rules.PhoneNumberNormalizer
import fr.moxxie.prefixblock.rules.RuleList
import fr.moxxie.prefixblock.rules.RuleType
import fr.moxxie.prefixblock.rules.RuleValidator
import fr.moxxie.prefixblock.rules.detection.ObservedCall
import fr.moxxie.prefixblock.rules.detection.Sensitivity
import fr.moxxie.prefixblock.rules.detection.SignalType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class ActiveSignalsTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC)
    private val hour = 3_600_000L
    private val ruleDao = FakeRuleDao()
    private val rules = RoomRuleRepository(ruleDao, RuleValidator(PhoneNumberNormalizer()), { "gp" }, clock)
    private val detection = FakeDetectionRepository()
    private val settings = FakeSettingsRepository()
    private val signals = ActiveSignals(detection, rules, settings, PhoneNumberNormalizer(), { "gp" }, clock)

    private suspend fun seedDefaultRules() =
        DefaultRules.initial.forEach { ruleDao.insert(RuleEntity.fromDomain(it, createdAt = 0)) }

    private fun observe(number: String, countryCode: Int, hoursAgo: Long) {
        detection.calls.value += ObservedCall(number, countryCode, clock.millis() - hoursAgo * hour)
    }

    /** Campagne Wangiri depuis la Jamaïque : laissée passer par la règle par défaut +1. */
    private fun jamaicaCampaign() {
        observe("+18762345101", 1, hoursAgo = 3)
        observe("+18762345102", 1, hoursAgo = 2)
        observe("+18762345103", 1, hoursAgo = 1)
    }

    @Test
    fun `campaign let through by the default +1 rule is reported`() = runTest {
        seedDefaultRules()
        jamaicaCampaign()
        val signal = signals.observeActive().first().single()
        assertEquals(SignalType.NUMBER_SEQUENCE, signal.type)
        assertEquals("+1876234510", signal.pattern)
    }

    @Test
    fun `dismissed alert stays hidden until the next call`() = runTest {
        jamaicaCampaign()
        val signal = signals.observeActive().first().single()

        detection.dismiss(signal.key, at = clock.millis())
        assertTrue(signals.observeActive().first().isEmpty())

        observe("+18762345104", 1, hoursAgo = 0)
        // Nouvel appel à la même date que le refus : toujours masqué ; un appel postérieur la ferait revenir.
        assertTrue(signals.observeActive().first().isEmpty())
        detection.dismiss(signal.key, at = clock.millis() - hour)
        assertEquals(1, signals.observeActive().first().size)
    }

    @Test
    fun `alert disappears once a rule blocks the campaign`() = runTest {
        seedDefaultRules()
        jamaicaCampaign()
        rules.addRule(RuleDraft(RuleList.BLACKLIST, RuleType.PREFIX, "+18762345"))
        assertTrue(signals.observeActive().first().isEmpty())
    }

    @Test
    fun `repeated calls from a number the user trusts are not reported`() = runTest {
        repeat(3) { observe("+447911123456", 44, hoursAgo = it.toLong()) }
        assertEquals(1, signals.observeActive().first().size)

        rules.addRule(RuleDraft(RuleList.WHITELIST, RuleType.NUMBER, "+447911123456"))
        assertTrue(signals.observeActive().first().isEmpty())
    }

    @Test
    fun `local callers from the network country never make a burst`() = runTest {
        listOf("+590690101010", "+590690202020", "+590690303030", "+590690404040", "+590690505050", "+590690606060")
            .forEachIndexed { i, number -> observe(number, 590, hoursAgo = i.toLong()) }
        assertTrue(signals.observeActive().first().isEmpty())
    }

    @Test
    fun `sensitivity setting changes the result`() = runTest {
        repeat(2) { observe("+447911123456", 44, hoursAgo = it.toLong()) }
        assertTrue(signals.observeActive().first().isEmpty())
        settings.sensitivity.value = Sensitivity.SENSITIVE
        assertEquals(SignalType.REPEATED_NUMBER, signals.observeActive().first().single().type)
    }
}
