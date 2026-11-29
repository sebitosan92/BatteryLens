package pl.batterylens.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import pl.batterylens.domain.LEGACY_KINDS
import pl.batterylens.domain.LEGACY_STATES

/** 1 → 2: migawki UID z batterystats. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS Counter (time INTEGER NOT NULL, uid INTEGER NOT NULL, epoch INTEGER NOT NULL, label TEXT NOT NULL, mah REAL, cpu INTEGER, locks TEXT NOT NULL, PRIMARY KEY(time,uid))")
    }
}

/**
 * 2 → 3: log poleceń uprzywilejowanych, dzienna kondycja baterii oraz kody zamiast polskich słów
 * w Dzienniku zmian (np. „Ekran” → screen, „Wykonano” → done, „Błąd: x” → error:x).
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `CommandLog` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, `command` TEXT NOT NULL, `code` INTEGER, `durationMs` INTEGER NOT NULL, `error` TEXT)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_CommandLog_time` ON `CommandLog` (`time`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `HealthPoint` (`day` INTEGER NOT NULL, `capacityMah` REAL NOT NULL, `samples` INTEGER NOT NULL, `cycles` INTEGER, PRIMARY KEY(`day`))")
        LEGACY_KINDS.forEach { (old, code) -> db.execSQL("UPDATE `Change` SET kind=? WHERE kind=?", arrayOf(code, old)) }
        LEGACY_STATES.forEach { (old, code) -> db.execSQL("UPDATE `Change` SET state=? WHERE state=?", arrayOf(code, old)) }
        db.execSQL("UPDATE `Change` SET state='error:' || substr(state, 7) WHERE state LIKE 'Błąd: %'")
    }
}
