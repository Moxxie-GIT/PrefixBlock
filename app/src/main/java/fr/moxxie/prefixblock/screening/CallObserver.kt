package fr.moxxie.prefixblock.screening

import fr.moxxie.prefixblock.data.detection.DetectionRepository
import fr.moxxie.prefixblock.data.settings.SettingsRepository
import fr.moxxie.prefixblock.rules.RuleList
import fr.moxxie.prefixblock.rules.RuleType
import kotlinx.coroutines.flow.first
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mode observation de la détection : note les appels inconnus que PrefixBlock a laissé sonner.
 * N'intervient qu'**après** la réponse à Telecom, jamais dans la décision.
 *
 * Ne sont pas notés : les appels bloqués (déjà dans l'historique), les numéros masqués ou
 * illisibles, les numéros autorisés explicitement (liste blanche, numéro complet) et, bien sûr,
 * les contacts, pour lesquels Telecom n'appelle pas PrefixBlock.
 */
@Singleton
class CallObserver @Inject constructor(
    private val detection: DetectionRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {

    suspend fun onVerdict(verdict: ScreeningVerdict) {
        if (verdict !is ScreeningVerdict.Allow) return
        val number = verdict.number ?: return
        if (verdict.reason != AllowReason.NO_MATCH && verdict.reason != AllowReason.WHITELISTED) return
        val trustedNumber = verdict.rule?.let { it.list == RuleList.WHITELIST && it.type == RuleType.NUMBER } == true
        if (trustedNumber || !settings.observationEnabled.first()) return
        detection.recordAllowedCall(number, clock.millis())
    }
}
