package fr.moxxie.prefixblock.ui.detection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.moxxie.prefixblock.data.db.PatternCount
import fr.moxxie.prefixblock.data.detection.SignalRepository
import fr.moxxie.prefixblock.data.detection.DetectionRepository
import fr.moxxie.prefixblock.data.history.BlockedCallRepository
import fr.moxxie.prefixblock.data.settings.SettingsRepository
import fr.moxxie.prefixblock.rules.PhoneNumberNormalizer
import fr.moxxie.prefixblock.rules.RuleType
import fr.moxxie.prefixblock.rules.detection.Sensitivity
import fr.moxxie.prefixblock.rules.detection.Signal
import fr.moxxie.prefixblock.rules.detection.SignalType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

/** Alerte prête à afficher : numéros groupés (`+44 7911 123456`). */
data class SignalItem(
    val signal: Signal,
    /** Motif proposé, groupé s'il s'agit d'un numéro complet. */
    val displayPattern: String,
    val displayNumbers: List<String>,
    /** Région ISO de l'origine (`JM`, `GB`, `001` pour un service non géographique). */
    val originRegion: String?,
)

data class DetectionUiState(
    val loading: Boolean = true,
    val observationEnabled: Boolean = true,
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val signals: List<SignalItem> = emptyList(),
    /** Appels inconnus qui ont sonné ces 7 derniers jours. */
    val observedCalls: Int = 0,
    /** Règles qui ont rejeté le plus d'appels ces 30 derniers jours. */
    val topBlocked: List<PatternCount> = emptyList(),
)

@HiltViewModel
class DetectionViewModel @Inject constructor(
    signals: SignalRepository,
    private val detection: DetectionRepository,
    private val settings: SettingsRepository,
    blockedCalls: BlockedCallRepository,
    private val normalizer: PhoneNumberNormalizer,
    private val clock: Clock,
) : ViewModel() {

    val uiState: StateFlow<DetectionUiState> = combine(
        signals.observeActive().map { signals -> signals.map { it.toItem() } },
        detection.observeCalls().map { it.size },
        blockedCalls.observeTopPatterns(clock.millis() - STATS_PERIOD_MILLIS, TOP_PATTERNS),
        settings.observationEnabled,
        settings.sensitivity,
    ) { signals, observed, top, observation, sensitivity ->
        DetectionUiState(
            loading = false,
            observationEnabled = observation,
            sensitivity = sensitivity,
            signals = signals,
            observedCalls = observed,
            topBlocked = top,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetectionUiState())

    /** Masque l'alerte jusqu'au prochain appel concerné. */
    fun dismiss(signal: Signal) {
        viewModelScope.launch { detection.dismiss(signal.key, clock.millis()) }
    }

    fun setObservationEnabled(enabled: Boolean) {
        viewModelScope.launch { settings.setObservationEnabled(enabled) }
    }

    fun setSensitivity(sensitivity: Sensitivity) {
        viewModelScope.launch { settings.setSensitivity(sensitivity) }
    }

    fun clearObservedCalls() {
        viewModelScope.launch { detection.clearObservedCalls() }
    }

    private fun Signal.toItem() = SignalItem(
        signal = this,
        displayPattern = if (suggestedRuleType == RuleType.NUMBER) normalizer.formatForDisplay(pattern) else pattern,
        displayNumbers = numbers.map(normalizer::formatForDisplay),
        originRegion = originRegion(),
    )

    /**
     * Origine affichée : pour une rafale sur tout un indicatif (`+44`), le pays principal de
     * l'indicatif ; sinon la région du numéro (`+1 876…` → Jamaïque, `+44 7911…` → Guernesey).
     */
    private fun Signal.originRegion(): String? {
        val code = countryCode
        return if (type == SignalType.ZONE_BURST && code != null && code != NANP_COUNTRY_CODE) {
            normalizer.mainRegionForCountryCode(code)
        } else {
            numbers.firstOrNull()?.let(normalizer::regionOf)
        }
    }

    private companion object {
        const val STATS_PERIOD_MILLIS = 30L * 24 * 60 * 60 * 1000
        const val TOP_PATTERNS = 5
        const val NANP_COUNTRY_CODE = 1
    }
}
