package hu.bkkmenetrend.ui.screens.games

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.core.Mode
import hu.bkkmenetrend.core.Timetable
import hu.bkkmenetrend.core.TransitIndex
import hu.bkkmenetrend.data.Games
import hu.bkkmenetrend.ui.components.LineBadge
import hu.bkkmenetrend.ui.components.PrimaryButton
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.ui.screens.AppTopBar
import hu.bkkmenetrend.ui.screens.WithTimetable
import hu.bkkmenetrend.ui.screens.appContainer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private const val QUESTIONS = 10
private const val SECONDS_PER_QUESTION = 15

/** Egy kvízkérdés: a válasz lehet szöveg vagy vonaljelzés. */
data class QuizQuestion(val text: String, val options: List<String>, val routeOptions: List<Int>?, val correct: Int, val explain: String)

/** Kérdések generálása a valódi, offline menetrendből. */
object QuizGenerator {
    private fun mainPattern(tt: Timetable, r: Int) =
        tt.patterns.indices.filter { tt.patterns[it].routeIndex == r }.maxByOrNull { tt.patterns[it].tripCount }

    fun generate(idx: TransitIndex, rnd: Random = Random(System.nanoTime())): List<QuizQuestion> {
        val tt = idx.tt
        val routes = tt.routes.indices.filter {
            tt.routes[it].mode in setOf(Mode.METRO, Mode.TRAM, Mode.TROLLEY, Mode.BUS, Mode.SUBURBAN_RAIL, Mode.NIGHT_BUS) &&
                (mainPattern(tt, it)?.let { p -> tt.patterns[p].stops.size >= 5 } ?: false)
        }
        val out = ArrayList<QuizQuestion>()
        var guard = 0
        while (out.size < QUESTIONS && guard++ < 200) {
            val r = routes.random(rnd)
            val route = tt.routes[r]
            val p = tt.patterns[mainPattern(tt, r) ?: continue]
            val first = tt.stops.names[p.stops.first()]; val last = tt.stops.names[p.stops.last()]
            val sameMode = routes.filter { it != r && tt.routes[it].mode == route.mode && tt.routes[it].shortName != route.shortName }
            val q: QuizQuestion? = when (rnd.nextInt(4)) {
                0 -> { // melyik vonal köti össze
                    val opts = (sameMode.shuffled(rnd).distinctBy { tt.routes[it].shortName }.take(3) + r).shuffled(rnd)
                    if (opts.size < 4) null else QuizQuestion(
                        "Melyik ${route.mode.labelHu.lowercase()} jár ezek között?\n$first ⇄ $last",
                        opts.map { tt.routes[it].shortName }, opts, opts.indexOf(r),
                        "A(z) ${route.shortName} végállomásai: $first és $last.",
                    )
                }
                1 -> { // melyik megálló van a vonalon
                    val onRoute = p.stops.map { idx.groupOf(it).name }.toSet()
                    val correct = onRoute.filter { it != first && it != last }.randomOrNull(rnd) ?: continue
                    val wrong = idx.groups.asSequence().map { it.name }.filter { it !in onRoute }.distinct().shuffled(rnd).take(3).toList()
                    val opts = (wrong + correct).shuffled(rnd)
                    QuizQuestion("Melyik megállót érinti a(z) ${route.shortName} ${route.mode.labelHu.lowercase()}?", opts, null, opts.indexOf(correct),
                        "A(z) ${route.shortName} megáll itt: $correct.")
                }
                2 -> { // hány megálló
                    val n = p.stops.size
                    val opts = (listOf(n) + listOf(n - 3, n + 2, n + 5, n - 6).filter { it > 1 }.shuffled(rnd).take(3)).shuffled(rnd)
                    QuizQuestion("Hány megállója van a(z) ${route.shortName} vonalnak $first felől $last felé?",
                        opts.map { it.toString() }, null, opts.indexOf(n), "Pontosan $n megálló (a végállomásokkal együtt).")
                }
                else -> { // melyik végállomás
                    val wrong = idx.groups.asSequence().filter { g -> g.routes.isNotEmpty() && g.name != last && g.name != first }
                        .map { it.name }.distinct().shuffled(rnd).take(3).toList()
                    val opts = (wrong + last).shuffled(rnd)
                    QuizQuestion("Hová tart a(z) ${route.shortName} $first felől?", opts, null, opts.indexOf(last),
                        "A(z) ${route.shortName} végállomása ebben az irányban: $last.")
                }
            }
            if (q != null && out.none { it.text == q.text }) out += q
        }
        return out
    }
}

@Composable
fun QuizGameScreen(nav: Nav) {
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Vonalkvíz", onBack = nav::back)
        WaitingBanner()
        WithTimetable { tt -> Quiz(tt.index) }
    }
}

@Composable
private fun Quiz(idx: TransitIndex) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    var round by remember { mutableIntStateOf(0) }
    val questions = remember(round) { QuizGenerator.generate(idx) }
    var i by remember(round) { mutableIntStateOf(0) }
    var score by remember(round) { mutableIntStateOf(0) }
    var points by remember(round) { mutableIntStateOf(0) }
    var picked by remember(round, i) { mutableStateOf<Int?>(null) }
    var timeLeft by remember(round, i) { mutableFloatStateOf(1f) }
    var finished by remember(round) { mutableStateOf(false) }

    val q = questions.getOrNull(i)
    LaunchedEffect(round, i) {
        val start = System.currentTimeMillis()
        while (picked == null && !finished) {
            timeLeft = 1f - (System.currentTimeMillis() - start) / (SECONDS_PER_QUESTION * 1000f)
            if (timeLeft <= 0f) { picked = -1; break }
            delay(50)
        }
    }
    LaunchedEffect(picked) {
        if (picked != null && !finished) {
            delay(1600)
            if (i + 1 >= questions.size) {
                finished = true
                scope.launch { c.games.recordGame(Games.QUIZ, score) }
            } else i++
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (finished || q == null) {
            Spacer(Modifier.height(24.dp))
            Text(if (score == QUESTIONS) "Kvízmester! 🏆" else "Kvíz vége", style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Text("$score / ${questions.size} helyes válasz · $points pont", style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
            Spacer(Modifier.height(24.dp))
            PrimaryButton("Új kvíz", { round++ })
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${i + 1}. kérdés / ${questions.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$points pont", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Spacer(Modifier.height(8.dp))
        LinearProgressIndicator(progress = { timeLeft.coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
            color = if (timeLeft < 0.3f) Color(0xFFFF9500) else MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(20.dp))
        Text(q.text, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(20.dp))
        q.options.forEachIndexed { oi, opt ->
            val state = when {
                picked == null -> 0
                oi == q.correct -> 1
                oi == picked -> 2
                else -> 3
            }
            val bg by animateColorAsState(when (state) {
                1 -> Color(0xFF34C759).copy(alpha = 0.22f)
                2 -> Color(0xFFFF3B30).copy(alpha = 0.22f)
                else -> MaterialTheme.colorScheme.surfaceContainerLow
            }, label = "opt")
            Surface(
                onClick = {
                    if (picked == null) {
                        picked = oi
                        if (oi == q.correct) { score++; points += 10 + (timeLeft * 10).toInt() }
                    }
                },
                enabled = picked == null, shape = MaterialTheme.shapes.medium, color = bg,
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp).heightIn(min = 56.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    val ri = q.routeOptions?.getOrNull(oi)
                    if (ri != null) LineBadge(idx.tt.routes[ri], large = true)
                    else Text(opt, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (picked != null) {
            Spacer(Modifier.height(12.dp))
            Text((if (picked == q.correct) "✓ Helyes! " else if (picked == -1) "⏱ Lejárt az idő. " else "✗ Nem talált. ") + q.explain,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text("A kérdések a letöltött BKK menetrendből készülnek — offline is működik.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.outline)
    }
}
