package fr.moxxie.prefixblock.rules.detection

import fr.moxxie.prefixblock.rules.RuleType

/**
 * Appel entrant qui a sonné (non bloqué), gardé quelques jours pour la détection.
 *
 * @property number forme internationale (`+…`) si elle est connue, sinon chiffres bruts.
 */
data class ObservedCall(val number: String, val countryCode: Int?, val timestamp: Long)

/** Seuils de détection, réglables par l'utilisateur. */
enum class Sensitivity(
    /** Appels d'un même numéro. */
    val repeatedCalls: Int,
    /** Numéros différents dans un même bloc de 1 000. */
    val sequenceNumbers: Int,
    /** Numéros différents d'une même origine étrangère. */
    val burstNumbers: Int,
) {
    CAUTIOUS(repeatedCalls = 4, sequenceNumbers = 4, burstNumbers = 8),
    NORMAL(repeatedCalls = 3, sequenceNumbers = 3, burstNumbers = 5),
    SENSITIVE(repeatedCalls = 2, sequenceNumbers = 2, burstNumbers = 3),
}

enum class SignalType {
    /** Un même numéro rappelle plusieurs fois. */
    REPEATED_NUMBER,

    /** Plusieurs numéros qui se suivent (même bloc de 1 000) : signature typique du Wangiri. */
    NUMBER_SEQUENCE,

    /** Nombreux numéros différents d'une même origine étrangère. */
    ZONE_BURST,
}

/**
 * Comportement suspect et règle de blocage proposée. **Rien n'est bloqué** tant que l'utilisateur
 * n'a pas créé la règle (CLAUDE.md §1, règle 2).
 *
 * @property pattern motif de la règle proposée : numéro complet ou préfixe international.
 * @property numbers numéros distincts concernés, du plus récent au plus ancien.
 */
data class Signal(
    val type: SignalType,
    val pattern: String,
    val countryCode: Int?,
    val numbers: List<String>,
    val callCount: Int,
    val firstCallAt: Long,
    val lastCallAt: Long,
) {
    /** Identifiant stable, pour mémoriser qu'une alerte a été ignorée. */
    val key: String get() = "${type.name}:$pattern"

    val suggestedRuleType: RuleType
        get() = if (type == SignalType.REPEATED_NUMBER) RuleType.NUMBER else RuleType.PREFIX
}

/**
 * Repère les comportements suspects parmi les appels qui ont sonné (CLAUDE.md §8, « Détection »).
 *
 * Un comportement ne prouve pas un spam : le résultat sert uniquement à **signaler** et à
 * **proposer** une règle. La durée des appels n'est pas connue (il faudrait lire le journal
 * d'appels) : les appels courts ne sont donc pas un critère.
 */
class CallPatternDetector {

    /**
     * @param now date de l'analyse ; seuls les appels des [WINDOW_MILLIS] précédentes comptent.
     * @param homeCountryCode indicatif du pays du réseau : exclu des rafales, car les appels
     * locaux d'inconnus sont normaux (livreurs, cabinets…).
     */
    fun detect(
        calls: List<ObservedCall>,
        now: Long,
        sensitivity: Sensitivity,
        homeCountryCode: Int?,
    ): List<Signal> {
        val recent = calls.filter { it.timestamp in (now - WINDOW_MILLIS)..now }
        val repeated = repeatedNumbers(recent, sensitivity)
        val sequences = sequences(recent, sensitivity)
        // Une séquence est plus précise qu'une rafale sur la même origine : on garde la séquence.
        val bursts = bursts(recent, sensitivity, homeCountryCode)
            .filterNot { burst -> sequences.any { it.pattern.startsWith(burst.pattern) } }
        return (repeated + sequences + bursts).sortedByDescending { it.lastCallAt }
    }

    private fun repeatedNumbers(calls: List<ObservedCall>, sensitivity: Sensitivity): List<Signal> =
        calls.filter { it.number.startsWith('+') }
            .groupBy { it.number }
            .filterValues { it.size >= sensitivity.repeatedCalls }
            .map { (number, group) -> signal(SignalType.REPEATED_NUMBER, number, group) }

    private fun sequences(calls: List<ObservedCall>, sensitivity: Sensitivity): List<Signal> =
        calls.filter { it.number.startsWith('+') && it.number.length - 1 >= MIN_SEQUENCE_DIGITS }
            .groupBy { it.number.dropLast(SEQUENCE_BLOCK_DIGITS) }
            .values
            .filter { group -> group.distinctNumbers().size >= maxOf(2, sensitivity.sequenceNumbers) }
            .map { group -> signal(SignalType.NUMBER_SEQUENCE, commonPrefix(group.distinctNumbers()), group) }

    private fun bursts(calls: List<ObservedCall>, sensitivity: Sensitivity, homeCountryCode: Int?): List<Signal> =
        calls.filter { it.number.startsWith('+') && it.countryCode != null && it.countryCode != homeCountryCode }
            .groupBy { zoneOf(it) }
            .values
            .filter { group -> group.distinctNumbers().size >= sensitivity.burstNumbers }
            .map { group -> signal(SignalType.ZONE_BURST, zoneOf(group.first()), group) }

    /** Origine d'un appel : l'indicatif pays, ou l'indicatif régional pour le +1 (`+1876` Jamaïque). */
    private fun zoneOf(call: ObservedCall): String =
        if (call.countryCode == NANP) call.number.take(NANP_ZONE_LENGTH) else "+${call.countryCode}"

    private fun signal(type: SignalType, pattern: String, group: List<ObservedCall>): Signal {
        val sorted = group.sortedByDescending { it.timestamp }
        return Signal(
            type = type,
            pattern = pattern,
            countryCode = group.first().countryCode,
            numbers = sorted.map { it.number }.distinct(),
            callCount = group.size,
            firstCallAt = sorted.last().timestamp,
            lastCallAt = sorted.first().timestamp,
        )
    }

    private fun List<ObservedCall>.distinctNumbers(): List<String> = map { it.number }.distinct()

    private fun commonPrefix(numbers: List<String>): String =
        numbers.reduce { prefix, number -> prefix.commonPrefixWith(number) }

    companion object {
        /** Période analysée, et durée de conservation des appels observés. */
        const val WINDOW_MILLIS = 7L * 24 * 60 * 60 * 1000

        /** Une séquence regroupe les numéros qui ne diffèrent que par leurs 3 derniers chiffres. */
        private const val SEQUENCE_BLOCK_DIGITS = 3
        private const val MIN_SEQUENCE_DIGITS = 8
        private const val NANP = 1
        private const val NANP_ZONE_LENGTH = 5 // « +1 » + indicatif régional à 3 chiffres
    }
}
