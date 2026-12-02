package fr.moxxie.prefixblock.data.db

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

/**
 * Base locale de PrefixBlock (stockage chiffré par l'utilisateur, donc inaccessible avant le
 * premier déverrouillage après un redémarrage).
 *
 * Le schéma est exporté dans `app/schemas/` : toute évolution passe par une migration
 * (jamais de migration destructive, qui effacerait les règles de l'utilisateur).
 *
 * Versions :
 * 1. Règles et appels rejetés.
 * 2. Appels observés et alertes ignorées (détection). Ajout de tables seulement : migration
 *    automatique.
 */
@Database(
    entities = [
        RuleEntity::class,
        BlockedCallEntity::class,
        ObservedCallEntity::class,
        DismissedSignalEntity::class,
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class PrefixBlockDatabase : RoomDatabase() {
    abstract fun ruleDao(): RuleDao
    abstract fun blockedCallDao(): BlockedCallDao
    abstract fun observedCallDao(): ObservedCallDao

    companion object {
        const val NAME = "prefixblock.db"
    }
}
