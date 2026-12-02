package fr.moxxie.prefixblock.ui.detection

import fr.moxxie.prefixblock.data.detection.FakeDetectionRepository
import fr.moxxie.prefixblock.data.detection.FakeSettingsRepository
import fr.moxxie.prefixblock.data.detection.FakeSignalRepository
import fr.moxxie.prefixblock.data.history.BlockedCall
import fr.moxxie.prefixblock.data.history.FakeBlockedCallRepository
import fr.moxxie.prefixblock.rules.PhoneNumberNormalizer
import fr.moxxie.prefixblock.rules.RuleType
import fr.moxxie.prefixblock.rules.detection.ObservedCall
import fr.moxxie.prefixblock.rules.detection.Sensitivity
import fr.moxxie.prefixblock.rules.detection.Signal
import fr.moxxie.prefixblock.rules.detection.SignalType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class DetectionViewModelTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-02T12:00:00Z"), ZoneOffset.UTC)
    private val repeated = Signal(
        SignalType.REPEATED_NUMBER, "+447911123456", 44, listOf("+447911123456"), 3, 0, clock.millis(),
    )
    private val signals = FakeSignalRepository(listOf(repeated))
    private val detection = FakeDetectionRepository()
    private val settings = FakeSettingsRepository()
    private val history = FakeBlockedCallRepository(
        listOf(
            BlockedCall(1, clock.millis() - 1_000, "+870773111632", 870, 1, "+870", RuleType.PREFIX),
            BlockedCall(2, clock.millis() - 2_000, "+870773111633", 870, 1, "+870", RuleType.PREFIX),
            BlockedCall(3, clock.millis() - 3_000, "+67455512345", 674, 2, "+674", RuleType.PREFIX),
        ),
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel() =
        DetectionViewModel(signals, detection, settings, history, PhoneNumberNormalizer(), clock).also { vm ->
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }
        }

    @Test
    fun `alerts are shown with readable numbers and their origin`() = runTest {
        val item = viewModel().uiState.value.signals.single()
        assertEquals("+44 7911 123456", item.displayPattern)
        assertEquals("+44 7911 123456 est un numéro de Guernesey", "GG", item.originRegion)
    }

    @Test
    fun `burst on a whole country code is named after its main country`() = runTest {
        signals.signals.value = listOf(
            Signal(SignalType.ZONE_BURST, "+44", 44, listOf("+447911123456", "+447400123456"), 5, 0, clock.millis()),
        )
        assertEquals("GB", viewModel().uiState.value.signals.single().originRegion)
    }

    @Test
    fun `statistics list the rules that blocked the most calls`() = runTest {
        val top = viewModel().uiState.value.topBlocked
        assertEquals(listOf("+870" to 2, "+674" to 1), top.map { it.pattern to it.count })
    }

    @Test
    fun `observed calls are counted`() = runTest {
        detection.calls.value = listOf(ObservedCall("+447911123456", 44, clock.millis()))
        assertEquals(1, viewModel().uiState.value.observedCalls)
    }

    @Test
    fun `dismissing records the alert key and the date`() = runTest {
        viewModel().dismiss(repeated)
        assertEquals(mapOf(repeated.key to clock.millis()), detection.dismissed.value)
    }

    @Test
    fun `settings are applied`() = runTest {
        val viewModel = viewModel()
        assertTrue(viewModel.uiState.value.observationEnabled)

        viewModel.setObservationEnabled(false)
        viewModel.setSensitivity(Sensitivity.CAUTIOUS)

        assertFalse(viewModel.uiState.value.observationEnabled)
        assertEquals(Sensitivity.CAUTIOUS, viewModel.uiState.value.sensitivity)
    }

    @Test
    fun `observed calls can be cleared`() = runTest {
        detection.calls.value = listOf(ObservedCall("+447911123456", 44, clock.millis()))
        val viewModel = viewModel()
        viewModel.clearObservedCalls()
        assertEquals(0, viewModel.uiState.value.observedCalls)
    }
}
