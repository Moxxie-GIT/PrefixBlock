package fr.moxxie.prefixblock.data.detection

import fr.moxxie.prefixblock.data.db.DismissedSignalEntity
import fr.moxxie.prefixblock.data.db.ObservedCallDao
import fr.moxxie.prefixblock.data.db.ObservedCallEntity
import fr.moxxie.prefixblock.data.region.DefaultRegionProvider
import fr.moxxie.prefixblock.data.rules.RuleRepository
import fr.moxxie.prefixblock.data.settings.SettingsRepository
import fr.moxxie.prefixblock.rules.Decision
import fr.moxxie.prefixblock.rules.NormalizedNumber
import fr.moxxie.prefixblock.rules.PhoneNumberNormalizer
import fr.moxxie.prefixblock.rules.RuleEngine
import fr.moxxie.prefixblock.rules.RuleList
import fr.moxxie.prefixblock.rules.RuleType
import fr.moxxie.prefixblock.rules.detection.CallPatternDetector
import fr.moxxie.prefixblock.rules.detection.ObservedCall
import fr.moxxie.prefixblock.rules.detection.Signal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Données de la détection : appels inconnus qui ont sonné (gardés [CallPatternDetector.WINDOW_MILLIS])
 * et alertes ignorées.
 */
interface DetectionRepository {
    /** Note un appel inconnu qui a sonné, et oublie ceux qui ont dépassé la durée de conservation. */
    suspend fun recordAllowedCall(number: NormalizedNumber, timestamp: Long)
    fun observeCalls(): Flow<List<ObservedCall>>

    /** Clé d'alerte → date à laquelle l'utilisateur l'a ignorée. */
    fun observeDismissed(): Flow<Map<String, Long>>
    suspend fun dismiss(signalKey: String, at: Long)
    suspend fun clearObservedCalls()
}

@Singleton
class RoomDetectionRepository @Inject constructor(
    private val dao: ObservedCallDao,
    private val clock: Clock,
) : DetectionRepository {

    override suspend fun recordAllowedCall(number: NormalizedNumber, timestamp: Long) {
        dao.insert(
            ObservedCallEntity(
                timestamp = timestamp,
                number = number.international ?: number.raw,
                countryCode = number.countryCode,
            ),
        )
        val expired = clock.millis() - CallPatternDetector.WINDOW_MILLIS
        dao.deleteOlderThan(expired)
        dao.deleteDismissedOlderThan(expired)
    }

    override fun observeCalls(): Flow<List<ObservedCall>> =
        dao.observeSince(clock.millis() - CallPatternDetector.WINDOW_MILLIS)
            .map { calls -> calls.map { ObservedCall(it.number, it.countryCode, it.timestamp) } }

    override fun observeDismissed(): Flow<Map<String, Long>> =
        dao.observeDismissed().map { list -> list.associate { it.signalKey to it.dismissedAt } }

    override suspend fun dismiss(signalKey: String, at: Long) = dao.dismiss(DismissedSignalEntity(signalKey, at))

    override suspend fun clearObservedCalls() = dao.deleteAll()
}

/** Alertes de détection actives (voir [ActiveSignals]). */
interface SignalRepository {
    fun observeActive(): Flow<List<Signal>>
}

/**
 * Alertes de détection à montrer : comportements suspects des 7 derniers jours, sauf ceux que
 * l'utilisateur a ignorés (tant qu'aucun nouvel appel n'a eu lieu) et ceux que les règles
 * traitent déjà (numéros désormais bloqués, ou numéros autorisés explicitement).
 */
@Singleton
class ActiveSignals @Inject constructor(
    private val detection: DetectionRepository,
    private val rules: RuleRepository,
    private val settings: SettingsRepository,
    private val normalizer: PhoneNumberNormalizer,
    private val regionProvider: DefaultRegionProvider,
    private val clock: Clock,
) : SignalRepository {
    private val detector = CallPatternDetector()

    override fun observeActive(): Flow<List<Signal>> = combine(
        detection.observeCalls(),
        detection.observeDismissed(),
        rules.observeRules(),
        settings.sensitivity,
    ) { calls, dismissed, ruleList, sensitivity ->
        val engine = RuleEngine(ruleList)
        val home = normalizer.countryCodeForRegion(regionProvider.currentRegion())
        detector.detect(calls, clock.millis(), sensitivity, home)
            .filter { signal -> dismissed[signal.key]?.let { it < signal.lastCallAt } ?: true }
            .filterNot { signal -> signal.numbers.all { engine.handles(it, signal.countryCode) } }
    }.flowOn(Dispatchers.Default)

    /** Le numéro serait bloqué, ou il est autorisé explicitement : plus rien à signaler. */
    private fun RuleEngine.handles(number: String, countryCode: Int?): Boolean =
        when (val decision = evaluate(NormalizedNumber(number, number, countryCode))) {
            is Decision.Block -> true
            is Decision.Allow -> decision.rule?.let { it.list == RuleList.WHITELIST && it.type == RuleType.NUMBER } == true
        }
}
