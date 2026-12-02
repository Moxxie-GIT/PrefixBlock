package fr.moxxie.prefixblock.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.moxxie.prefixblock.rules.detection.Sensitivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Préférences de l'utilisateur (DataStore, fichier local non sauvegardé dans le cloud). */
interface SettingsRepository {
    /** Couleurs tirées du fond d'écran (Material You, Android 12+). Désactivé par défaut. */
    val dynamicColor: Flow<Boolean>
    suspend fun setDynamicColor(enabled: Boolean)

    /**
     * Mode observation de la détection : noter les appels inconnus qui ont sonné (7 jours).
     * Activé par défaut, comme le prévoit le cahier des charges.
     */
    val observationEnabled: Flow<Boolean>
    suspend fun setObservationEnabled(enabled: Boolean)

    val sensitivity: Flow<Sensitivity>
    suspend fun setSensitivity(sensitivity: Sensitivity)
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
) : SettingsRepository {

    private val dataStore = context.settingsDataStore

    // Fichier illisible : on garde les valeurs par défaut plutôt que de planter.
    private val preferences: Flow<Preferences> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    override val dynamicColor: Flow<Boolean> = preferences.map { it[DYNAMIC_COLOR] ?: false }.distinctUntilChanged()

    override suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[DYNAMIC_COLOR] = enabled }
    }

    override val observationEnabled: Flow<Boolean> =
        preferences.map { it[OBSERVATION] ?: true }.distinctUntilChanged()

    override suspend fun setObservationEnabled(enabled: Boolean) {
        dataStore.edit { it[OBSERVATION] = enabled }
    }

    override val sensitivity: Flow<Sensitivity> = preferences
        .map { prefs -> Sensitivity.entries.firstOrNull { it.name == prefs[SENSITIVITY] } ?: Sensitivity.NORMAL }
        .distinctUntilChanged()

    override suspend fun setSensitivity(sensitivity: Sensitivity) {
        dataStore.edit { it[SENSITIVITY] = sensitivity.name }
    }

    private companion object {
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val OBSERVATION = booleanPreferencesKey("detection_observation")
        val SENSITIVITY = stringPreferencesKey("detection_sensitivity")
    }
}
