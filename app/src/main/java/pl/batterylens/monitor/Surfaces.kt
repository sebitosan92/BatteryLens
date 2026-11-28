package pl.batterylens.monitor

import android.content.Context
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.glance.*
import androidx.glance.appwidget.*
import androidx.glance.action.*
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.layout.*
import androidx.glance.text.Text
import androidx.compose.ui.unit.dp
import pl.batterylens.ui.MainActivity

class LensWidget:GlanceAppWidget() {
    override suspend fun provideGlance(context:Context,id:GlanceId){
        val meta=context.getSharedPreferences("monitor",0)
        val summary=meta.getString("summary","Otwórz monitor").orEmpty()
        val profile=meta.getString("profile","BatteryLens").orEmpty()
        provideContent {
            Column(GlanceModifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.White)
                .clickable(actionStartActivity<MainActivity>()).padding(12.dp)) {
                Text(profile); Text(summary)
            }
        }
    }
}
class LensWidgetReceiver:GlanceAppWidgetReceiver(){override val glanceAppWidget=LensWidget()}
class LensTile:TileService(){
    override fun onStartListening(){
        val meta=getSharedPreferences("monitor",0)
        qsTile?.apply {
            label=meta.getString("summary","BatteryLens")
            subtitle=meta.getString("profile","Otwórz aplikację")
            state=if(meta.getBoolean("enabled",false) && System.currentTimeMillis()-meta.getLong("beat",0)<180000) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }
    override fun onClick(){startActivityAndCollapse(openApp())}
}
