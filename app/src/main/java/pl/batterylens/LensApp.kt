package pl.batterylens

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import pl.batterylens.data.LensDb
import pl.batterylens.privileged.Bridge

val Context.preferences by preferencesDataStore("ustawienia")

@dagger.hilt.android.HiltAndroidApp
class LensApp : Application() {
    @javax.inject.Inject lateinit var db:LensDb
    @javax.inject.Inject lateinit var bridge:Bridge
    /** Jeden wspólny miernik dla UI i monitora, aby kalibracja prądu nie była prowadzona podwójnie. */
    val meter by lazy { pl.batterylens.data.Meter(this) }
}
@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
object Services {
    @dagger.Provides @javax.inject.Singleton
    fun bridge(@dagger.hilt.android.qualifiers.ApplicationContext c:Context)=Bridge(c)
    @dagger.Provides @javax.inject.Singleton
    fun database(@dagger.hilt.android.qualifiers.ApplicationContext c:Context):LensDb =
        Room.databaseBuilder(c, LensDb::class.java, "lens.db").addMigrations(object:androidx.room.migration.Migration(1,2){
        override fun migrate(db:androidx.sqlite.db.SupportSQLiteDatabase){
            db.execSQL("CREATE TABLE IF NOT EXISTS Counter (time INTEGER NOT NULL, uid INTEGER NOT NULL, epoch INTEGER NOT NULL, label TEXT NOT NULL, mah REAL, cpu INTEGER, locks TEXT NOT NULL, PRIMARY KEY(time,uid))")
        }
    }).build()

}
val Context.lens get() = applicationContext as LensApp



