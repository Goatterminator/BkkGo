package hu.bkkmenetrend.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hu.bkkmenetrend.AppContainer
import hu.bkkmenetrend.container
import hu.bkkmenetrend.data.Freshness
import hu.bkkmenetrend.data.NetState
import hu.bkkmenetrend.data.TimetableState
import hu.bkkmenetrend.data.freshness
import hu.bkkmenetrend.util.Fmt
import kotlinx.coroutines.delay

@Composable
fun appContainer(): AppContainer = LocalContext.current.container

@Composable
fun timetableState(): State<TimetableState> = appContainer().timetable.state.collectAsStateWithLifecycle()

@Composable
fun netState(): State<NetState> = appContainer().connectivity.state.collectAsStateWithLifecycle()

/** Percenként (vagy megadott időközönként) frissülő „most” időbélyeg másodpercben. */
@Composable
fun nowTicker(periodMs: Long = 20_000): Long {
    val s = remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(periodMs) {
        while (true) { delay(periodMs); s.longValue = System.currentTimeMillis() / 1000 }
    }
    return s.longValue
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(title: String, onBack: (() -> Unit)? = null, subtitle: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = {
            androidx.compose.foundation.layout.Column {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Vissza") }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
    )
}

/** Megjeleníti a tartalmat, ha a menetrend betöltődött; addig töltésjelzőt mutat. */
@Composable
fun WithTimetable(content: @Composable (TimetableState.Ready) -> Unit) {
    val st by timetableState()
    when (val s = st) {
        is TimetableState.Ready -> content(s)
        is TimetableState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        is TimetableState.Failed -> hu.bkkmenetrend.ui.components.EmptyState(
            Icons.AutoMirrored.Filled.ArrowBack, "A menetrend nem tölthető be", s.message,
        )
    }
}

fun TimetableState.Ready.statusText(): String = when (freshness()) {
    Freshness.EXPIRED -> "Menetrend lejárt"
    else -> "Menetrend: " + Fmt.ago(meta.compiledAtMillis)
}

fun TimetableState.Ready.needsWarning() = freshness() == Freshness.STALE || freshness() == Freshness.EXPIRED

fun TimetableState.Ready.warningText(): String? = when (freshness()) {
    Freshness.EXPIRED -> "A menetrendi adatok érvényessége lejárt (${Fmt.date(meta.endDay)}). Az útvonaltervek pontatlanok lehetnek — frissítsd az offline csomagot."
    Freshness.STALE -> "A menetrendi adatok ${Fmt.ago(meta.compiledAtMillis)} frissültek, és ${Fmt.date(meta.endDay)}-ig érvényesek. Érdemes frissíteni."
    else -> null
}

@Composable
fun produceTicking(key: Any?, periodMs: Long, block: suspend () -> Unit) {
    LaunchedEffect(key) {
        while (true) { block(); delay(periodMs) }
    }
}

@Composable
fun <T> produceOnce(key: Any?, initial: T, block: suspend () -> T): State<T> =
    produceState(initial, key) { value = block() }
