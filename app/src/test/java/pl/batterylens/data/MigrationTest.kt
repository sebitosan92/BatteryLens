package pl.batterylens.data

import android.app.Application
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.batterylens.domain.ChangeState
import pl.batterylens.domain.Kind

/** Migracja bazy z wersji 2 (polskie słowa) do 3 (kody, nowe tabele), sprawdzona przez otwarcie bazy w Room. */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class)
class MigrationTest {
    private val ctx = ApplicationProvider.getApplicationContext<Application>()

    @Test fun v2DataSurvivesAndIsConverted() {
        val name = "migration-test.db"
        ctx.deleteDatabase(name)
        // Baza w wersji 2, dokładnie jak zakładała ją poprzednia wersja aplikacji.
        FrameworkSQLiteOpenHelperFactory().create(SupportSQLiteOpenHelper.Configuration.builder(ctx).name(name)
            .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL("CREATE TABLE IF NOT EXISTS `Sample` (`time` INTEGER NOT NULL, `level` INTEGER, `ma` REAL, `average` REAL, `mv` INTEGER, `temp` REAL, `charge` INTEGER, `cycles` INTEGER, `charging` INTEGER NOT NULL, `screen` INTEGER NOT NULL, `idle` INTEGER NOT NULL, `thermal` INTEGER NOT NULL, `saver` INTEGER NOT NULL, `foreground` TEXT, PRIMARY KEY(`time`))")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `Change` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, `kind` TEXT NOT NULL, `target` TEXT NOT NULL, `previous` TEXT, `value` TEXT NOT NULL, `state` TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE IF NOT EXISTS `Counter` (`time` INTEGER NOT NULL, `uid` INTEGER NOT NULL, `epoch` INTEGER NOT NULL, `label` TEXT NOT NULL, `mah` REAL, `cpu` INTEGER, `locks` TEXT NOT NULL, PRIMARY KEY(`time`, `uid`))")
                    db.execSQL("INSERT INTO Change (time,kind,target,previous,value,state) VALUES (1,'Ekran','system/screen_off_timeout','600000','30000','Wykonano')")
                    db.execSQL("INSERT INTO Change (time,kind,target,previous,value,state) VALUES (2,'Ograniczenie','pl.x','allow','ignore','Cofnięto')")
                    db.execSQL("INSERT INTO Change (time,kind,target,previous,value,state) VALUES (3,'Doze','urządzenie','unforce','force-idle','Błąd: brak Shizuku')")
                    db.execSQL("INSERT INTO Sample VALUES (10,50,-300.0,-300.0,4000,30.0,2500000,0,0,1,0,0,0,'pl.x')")
                }
                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {}
            }).build()).writableDatabase.close()

        val db = Room.databaseBuilder(ctx, LensDb::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3).allowMainThreadQueries().build()
        runBlocking {
            val changes = db.ledger().byIds(listOf(1, 2, 3)).sortedBy { it.id }
            assertEquals(listOf(Kind.SCREEN, Kind.RESTRICT, Kind.DOZE), changes.map { it.kind })
            assertEquals(ChangeState.DONE, changes[0].state)
            assertEquals(ChangeState.UNDONE, changes[1].state)
            assertTrue(ChangeState.isError(changes[2].state))
            assertEquals("brak Shizuku", ChangeState.message(changes[2].state))
            assertEquals(1, db.ledger().history(0).size)
            db.audit().health(HealthPoint(1, 4800.0, 5, null))
            assertEquals(1, db.audit().healthHistory().size)
        }
        db.close()
    }
}
