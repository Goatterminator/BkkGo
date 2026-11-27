package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.BuildConfig
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.util.Fmt

/** Adatforrások, licencek és az adatok jellege (menetrendi vs. valós idejű). */
@Composable
fun AboutScreen(nav: Nav) {
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Adatforrások", onBack = nav::back)
        WithTimetable { tt ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                H("Menetrendi adatok")
                P("Megállók, vonalak, járatok és menetrendek: ${tt.meta.publisher}, nyílt GTFS adatforrás.")
                P("Verzió: ${tt.meta.feedVersion}\nÉrvényes: ${Fmt.date(tt.meta.startDay)} – ${Fmt.date(tt.meta.endDay)}\nForrás: ${tt.meta.sourceUrl}")
                P("Ezek az adatok offline is elérhetők, és mindenhol „menetrend” jelöléssel szerepelnek.")
                H("Valós idejű adatok")
                P("Élő indulások, járműpozíciók és forgalmi hírek: BKK FUTÁR (opendata.bkk.hu) — GTFS-Realtime és FUTÁR API, saját API-kulccsal. " +
                    "Csak internetkapcsolat esetén jelennek meg, zöld „élő” jelöléssel. Ha egy előrejelzés 2 percnél, egy járműpozíció 3 percnél régebbi, nem mutatjuk élőként.")
                H("Térkép")
                P("Alaptérkép: OpenFreeMap © OpenMapTiles, adatok © OpenStreetMap közreműködők (ODbL). Megjelenítés: MapLibre Native (BSD licenc).")
                P("Címkeresés (online): a telefon rendszer-geokódoló szolgáltatása.")
                H("Útvonaltervezés")
                P("Az útvonaltervező a telefonon fut (RAPTOR algoritmus) a letöltött menetrendből, így internet nélkül is működik. A gyaloglási idők légvonalbeli távolságból becsültek.")
                H("Jogi tudnivaló")
                P("Ez nem a BKK Zrt. hivatalos alkalmazása. Az adatok tájékoztató jellegűek; utazás előtt ellenőrizd a hivatalos forrásokat (bkk.hu).")
                Spacer(Modifier.height(16.dp))
                Text("Verzió ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
            }
        }
    }
}

@Composable private fun H(t: String) {
    Text(t, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp).semantics { heading() })
}

@Composable private fun P(t: String) {
    Text(t, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
}
