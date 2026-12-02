package fr.moxxie.prefixblock.data.detection

import fr.moxxie.prefixblock.data.settings.SettingsRepository
import fr.moxxie.prefixblock.rules.NormalizedNumber
import fr.moxxie.prefixblock.rules.detection.ObservedCall
import fr.moxxie.prefixblock.rules.detection.Sensitivity
import fr.moxxie.prefixblock.rules.detection.Signal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Données de détection en mémoire. */
class FakeDetectionRepository : DetectionRepository {
    val calls = MutableStateFlow<List<ObservedCall>>(emptyList())
    val dismissed = MutableStateFlow<Map<String, Long>>(emptyMap())

    override suspend fun recordAllowedCall(number: NormalizedNumber, timestamp: Long) {
        calls.update { it + ObservedCall(number.international ?: number.raw, number.countryCode, timestamp) }
    }

    override fun observeCalls(): Flow<List<ObservedCall>> = calls
    override fun observeDismissed(): Flow<Map<String, Long>> = dismissed
    override suspend fun dismiss(signalKey: String, at: Long) = dismissed.update { it + (signalKey to at) }
    override suspend fun clearObservedCalls() = calls.update { emptyList() }
}

class FakeSettingsRepository : SettingsRepository {
    override val dynamicColor = MutableStateFlow(false)
    override suspend fun setDynamicColor(enabled: Boolean) { dynamicColor.value = enabled }
    override val observationEnabled = MutableStateFlow(true)
    override suspend fun setObservationEnabled(enabled: Boolean) { observationEnabled.value = enabled }
    override val sensitivity = MutableStateFlow(Sensitivity.NORMAL)
    override suspend fun setSensitivity(sensitivity: Sensitivity) { this.sensitivity.value = sensitivity }
}

class FakeSignalRepository(initial: List<Signal> = emptyList()) : SignalRepository {
    val signals = MutableStateFlow(initial)
    override fun observeActive(): Flow<List<Signal>> = signals
}
