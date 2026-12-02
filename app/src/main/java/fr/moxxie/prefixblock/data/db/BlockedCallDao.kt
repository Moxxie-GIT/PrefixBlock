package fr.moxxie.prefixblock.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import fr.moxxie.prefixblock.rules.RuleType
import kotlinx.coroutines.flow.Flow

/** Nombre d'appels rejetés par une règle. */
data class PatternCount(
    @ColumnInfo(name = "rule_pattern") val pattern: String,
    @ColumnInfo(name = "rule_type") val type: RuleType,
    val count: Int,
)

@Dao
interface BlockedCallDao {

    @Insert
    suspend fun insert(call: BlockedCallEntity): Long

    /**
     * Historique filtré pour l'écran Historique.
     * @param digits chiffres recherchés dans le numéro (chaîne vide : pas de recherche).
     */
    @Query(
        """
        SELECT * FROM blocked_calls
        WHERE timestamp >= :since AND (:digits = '' OR number LIKE '%' || :digits || '%')
        ORDER BY timestamp DESC
        """,
    )
    fun observeFiltered(since: Long, digits: String): Flow<List<BlockedCallEntity>>

    @Query("SELECT * FROM blocked_calls ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<BlockedCallEntity>>

    @Query("SELECT COUNT(*) FROM blocked_calls WHERE timestamp >= :since")
    fun observeCountSince(since: Long): Flow<Int>

    /** Règles qui ont rejeté le plus d'appels depuis [since] (statistiques de la détection). */
    @Query(
        """
        SELECT rule_pattern, rule_type, COUNT(*) AS count FROM blocked_calls
        WHERE timestamp >= :since
        GROUP BY rule_pattern, rule_type
        ORDER BY count DESC, rule_pattern
        LIMIT :limit
        """,
    )
    fun observeTopPatterns(since: Long, limit: Int): Flow<List<PatternCount>>

    @Query("DELETE FROM blocked_calls WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM blocked_calls")
    suspend fun deleteAll()
}
