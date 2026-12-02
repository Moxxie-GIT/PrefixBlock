package fr.moxxie.prefixblock.ui.detection

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.moxxie.prefixblock.R
import fr.moxxie.prefixblock.data.db.PatternCount
import fr.moxxie.prefixblock.rules.RuleType
import fr.moxxie.prefixblock.rules.detection.Sensitivity
import fr.moxxie.prefixblock.rules.detection.Signal
import fr.moxxie.prefixblock.rules.detection.SignalType
import fr.moxxie.prefixblock.ui.components.SectionHeader
import fr.moxxie.prefixblock.ui.components.appLocale
import fr.moxxie.prefixblock.ui.components.appPluralStringResource
import fr.moxxie.prefixblock.ui.components.countryName
import fr.moxxie.prefixblock.ui.components.formatCallDateTime
import fr.moxxie.prefixblock.ui.components.labelRes
import fr.moxxie.prefixblock.ui.theme.PrefixBlockTheme

/**
 * Détection de campagnes (CLAUDE.md §8). Mode observation uniquement : une alerte ne bloque rien,
 * elle ouvre l'éditeur avec une règle proposée que l'utilisateur valide ou non.
 */
@Composable
fun DetectionScreen(
    onCreateRule: (type: RuleType, pattern: String, label: String) -> Unit,
    viewModel: DetectionViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    DetectionContent(
        uiState = uiState,
        onCreateRule = onCreateRule,
        onDismiss = viewModel::dismiss,
        onObservationChange = viewModel::setObservationEnabled,
        onSensitivityChange = viewModel::setSensitivity,
        onClearObserved = viewModel::clearObservedCalls,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectionContent(
    uiState: DetectionUiState,
    onCreateRule: (type: RuleType, pattern: String, label: String) -> Unit,
    onDismiss: (Signal) -> Unit,
    onObservationChange: (Boolean) -> Unit,
    onSensitivityChange: (Sensitivity) -> Unit,
    onClearObserved: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_detection)) }) },
        modifier = modifier,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { ObservationCard(uiState, onObservationChange) }

            item { SectionHeader(stringResource(R.string.detection_section_alerts)) }
            if (uiState.signals.isEmpty() && !uiState.loading) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.detection_empty_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.detection_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            items(uiState.signals, key = { it.signal.key }) { item ->
                SignalCard(item, onCreateRule, onDismiss)
            }

            item {
                SectionHeader(stringResource(R.string.detection_section_stats))
                TopBlocked(uiState.topBlocked)
            }

            item {
                SectionHeader(stringResource(R.string.detection_section_settings))
                DetectionSettings(uiState.sensitivity, onSensitivityChange, onClear = { confirmClear = true })
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.detection_clear_confirm_title)) },
            text = { Text(stringResource(R.string.detection_clear_body)) },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClearObserved() }) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun ObservationCard(uiState: DetectionUiState, onObservationChange: (Boolean) -> Unit) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Icon(painterResource(R.drawable.ic_visibility), contentDescription = null)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.detection_observation_title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.detection_observation_body), style = MaterialTheme.typography.bodyMedium)
                }
            }
            ListItem(
                headlineContent = { Text(stringResource(R.string.detection_observation_switch)) },
                supportingContent = {
                    Text(
                        if (uiState.observationEnabled) {
                            appPluralStringResource(R.plurals.detection_observed_calls, uiState.observedCalls, uiState.observedCalls)
                        } else {
                            stringResource(R.string.detection_observation_off)
                        },
                    )
                },
                trailingContent = { Switch(checked = uiState.observationEnabled, onCheckedChange = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.toggleable(
                    value = uiState.observationEnabled,
                    role = Role.Switch,
                    onValueChange = onObservationChange,
                ),
            )
            Text(
                stringResource(R.string.detection_limit),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun SignalCard(
    item: SignalItem,
    onCreateRule: (type: RuleType, pattern: String, label: String) -> Unit,
    onDismiss: (Signal) -> Unit,
) {
    val signal = item.signal
    val locale = appLocale()
    val origin = item.originRegion?.let { region ->
        if (region == NON_GEOGRAPHIC_REGION) stringResource(R.string.detection_signal_burst_non_geo) else countryName(region, locale)
    } ?: signal.pattern
    val title = when (signal.type) {
        SignalType.REPEATED_NUMBER -> R.string.detection_signal_repeated_title
        SignalType.NUMBER_SEQUENCE -> R.string.detection_signal_sequence_title
        SignalType.ZONE_BURST -> R.string.detection_signal_burst_title
    }
    val body = when (signal.type) {
        SignalType.REPEATED_NUMBER ->
            stringResource(R.string.detection_signal_repeated_body, item.displayPattern, signal.callCount)
        SignalType.NUMBER_SEQUENCE ->
            stringResource(R.string.detection_signal_sequence_body, signal.numbers.size, signal.pattern)
        SignalType.ZONE_BURST ->
            stringResource(R.string.detection_signal_burst_body, signal.numbers.size, signal.pattern, origin)
    }
    val ruleLabel = when (signal.type) {
        SignalType.REPEATED_NUMBER -> stringResource(R.string.detection_rule_label_repeated)
        SignalType.NUMBER_SEQUENCE -> stringResource(R.string.detection_rule_label_sequence)
        SignalType.ZONE_BURST -> stringResource(R.string.detection_rule_label_burst, origin)
    }
    val lastCall = remember(signal.lastCallAt, locale) { formatCallDateTime(signal.lastCallAt, locale) }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(
                    painterResource(R.drawable.ic_radar),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                )
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            }
            Text(body, style = MaterialTheme.typography.bodyMedium)
            if (signal.type != SignalType.REPEATED_NUMBER) {
                NumbersPreview(item.displayNumbers)
            }
            Text(
                stringResource(R.string.detection_signal_last_call, lastCall),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (signal.type == SignalType.ZONE_BURST) {
                Text(
                    stringResource(R.string.detection_signal_burst_warning),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = { onDismiss(signal) }) { Text(stringResource(R.string.detection_signal_dismiss)) }
                FilledTonalButton(onClick = { onCreateRule(signal.suggestedRuleType, signal.pattern, ruleLabel) }) {
                    Text(stringResource(R.string.detection_signal_create_rule))
                }
            }
        }
    }
}

@Composable
private fun NumbersPreview(numbers: List<String>) {
    val shown = numbers.take(MAX_NUMBERS_SHOWN)
    val hidden = numbers.size - shown.size
    Column {
        shown.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        if (hidden > 0) {
            Text(
                appPluralStringResource(R.plurals.detection_signal_more_numbers, hidden, hidden),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TopBlocked(top: List<PatternCount>) {
    Text(
        stringResource(R.string.detection_top_blocked),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
    if (top.isEmpty()) {
        Text(stringResource(R.string.detection_top_blocked_empty), style = MaterialTheme.typography.bodyMedium)
        return
    }
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        top.forEachIndexed { index, entry ->
            if (index > 0) HorizontalDivider()
            ListItem(
                headlineContent = { Text(entry.pattern) },
                supportingContent = { Text(stringResource(entry.type.labelRes)) },
                trailingContent = {
                    Text(
                        appPluralStringResource(R.plurals.detection_blocked_count, entry.count, entry.count),
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@Composable
private fun DetectionSettings(sensitivity: Sensitivity, onChange: (Sensitivity) -> Unit, onClear: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            Sensitivity.entries.forEachIndexed { index, entry ->
                SegmentedButton(
                    selected = entry == sensitivity,
                    onClick = { onChange(entry) },
                    shape = SegmentedButtonDefaults.itemShape(index, Sensitivity.entries.size),
                ) {
                    Text(stringResource(entry.labelRes()))
                }
            }
        }
        Text(
            stringResource(
                R.string.detection_sensitivity_body,
                sensitivity.repeatedCalls,
                sensitivity.sequenceNumbers,
                sensitivity.burstNumbers,
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.detection_clear)) },
            supportingContent = { Text(stringResource(R.string.detection_clear_body)) },
            leadingContent = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
            modifier = Modifier.clickable(onClick = onClear),
        )
    }
}

@StringRes
private fun Sensitivity.labelRes(): Int = when (this) {
    Sensitivity.CAUTIOUS -> R.string.detection_sensitivity_cautious
    Sensitivity.NORMAL -> R.string.detection_sensitivity_normal
    Sensitivity.SENSITIVE -> R.string.detection_sensitivity_sensitive
}

private const val NON_GEOGRAPHIC_REGION = "001"
private const val MAX_NUMBERS_SHOWN = 3

@Preview
@Composable
private fun DetectionPreview() {
    val now = 1_795_537_516_768
    val signals = listOf(
        SignalItem(
            Signal(SignalType.NUMBER_SEQUENCE, "+447700900", 44, listOf("+447700900789", "+447700900456", "+447700900123"), 3, now - 3_600_000, now),
            "+447700900",
            listOf("+44 7700 900789", "+44 7700 900456", "+44 7700 900123"),
            "GB",
        ),
        SignalItem(
            Signal(SignalType.REPEATED_NUMBER, "+447911123456", 44, listOf("+447911123456"), 3, now - 7_200_000, now - 3_600_000),
            "+44 7911 123456",
            listOf("+44 7911 123456"),
            "GB",
        ),
    )
    PrefixBlockTheme {
        DetectionContent(
            DetectionUiState(loading = false, signals = signals, observedCalls = 12, topBlocked = listOf(PatternCount("+870", RuleType.PREFIX, 4))),
            { _, _, _ -> }, {}, {}, {}, {},
        )
    }
}
