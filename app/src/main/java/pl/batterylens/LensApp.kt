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
        Room.databaseBuilder(c, LensDb::class.java, "lens.db").addMigrations(pl.batterylens.data.MIGRATION_1_2, pl.batterylens.data.MIGRATION_2_3).build()

}
val Context.lens get() = applicationContext as LensApp



