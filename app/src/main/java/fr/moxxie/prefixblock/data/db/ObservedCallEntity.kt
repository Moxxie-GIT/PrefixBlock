package fr.moxxie.prefixblock.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Appel d'un numéro inconnu qui a sonné, gardé quelques jours pour la détection.
 * Seuls la date, le numéro et l'indicatif sont conservés (CLAUDE.md §8 : aucune donnée superflue).
 */
@Entity(tableName = "observed_calls", indices = [Index("timestamp")])
data class ObservedCallEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    /** Forme internationale si elle est connue, sinon le numéro tel que présenté. */
    val number: String,
    @ColumnInfo(name = "country_code") val countryCode: Int?,
)

/** Alerte de détection ignorée par l'utilisateur. Elle ne réapparaît qu'en cas de nouvel appel. */
@Entity(tableName = "dismissed_signals")
data class DismissedSignalEntity(
    @PrimaryKey @ColumnInfo(name = "signal_key") val signalKey: String,
    @ColumnInfo(name = "dismissed_at") val dismissedAt: Long,
)

@Dao
interface ObservedCallDao {

    @Insert
    suspend fun insert(call: ObservedCallEntity): Long

    @Query("SELECT * FROM observed_calls WHERE timestamp >= :since ORDER BY timestamp DESC")
    fun observeSince(since: Long): Flow<List<ObservedCallEntity>>

    @Query("DELETE FROM observed_calls WHERE timestamp < :before")
    suspend fun deleteOlderThan(before: Long)

    @Query("DELETE FROM observed_calls")
    suspend fun deleteAll()

    @Upsert
    suspend fun dismiss(signal: DismissedSignalEntity)

    @Query("SELECT * FROM dismissed_signals")
    fun observeDismissed(): Flow<List<DismissedSignalEntity>>

    @Query("DELETE FROM dismissed_signals WHERE dismissed_at < :before")
    suspend fun deleteDismissedOlderThan(before: Long)
}
