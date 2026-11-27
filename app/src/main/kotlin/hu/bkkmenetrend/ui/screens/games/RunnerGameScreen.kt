package hu.bkkmenetrend.ui.screens.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import hu.bkkmenetrend.core.BUDAPEST
import hu.bkkmenetrend.data.Games
import hu.bkkmenetrend.data.TimetableState
import hu.bkkmenetrend.ui.components.IosSegmented
import hu.bkkmenetrend.ui.components.PrimaryButton
import hu.bkkmenetrend.ui.nav.Nav
import hu.bkkmenetrend.ui.screens.AppTopBar
import hu.bkkmenetrend.ui.screens.WithTimetable
import hu.bkkmenetrend.ui.screens.appContainer
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/** Járművek a 3D futamhoz (saját, egyszerű grafika a BKK színvilágában). */
enum class RunnerVehicle(val label: String, val body: Color, val roof: Color, val hasPole: Boolean) {
    BUS("Busz", Color(0xFF009EE3), Color(0xFF0077AD), false),
    TRAM("Villamos", Color(0xFFFFD200), Color(0xFFD9B200), true),
    TROLLEY("Troli", Color(0xFFE41F18), Color(0xFFB0170F), true),
}

private enum class Kind { CAR, BARRIER, TICKET, STOP }

private class Obj(var z: Float, val lane: Int, val kind: Kind, val color: Color, val label: String = "") { var hit = false }
private class Building(var z: Float, val depth: Float, val height: Float, val side: Int, val tone: Float, val seed: Int)

private const val LANE_W = 3.3f
private const val CAM_H = 5.6f
private const val PLAYER_Z = 10f
private const val FAR = 230f

/** A játék teljes állapota; a Compose a `frame` számlálóra frissít. */
private class RunnerWorld(val stopNames: List<String>) {
    val rnd = Random(System.nanoTime())
    var lane = 1
    var laneX = 0f
    var speed = 14f
    var dist = 0f
    var score = 0
    private var scoreAcc = 0f
    var tickets = 0
    var passengers = 0
    var lives = 3
    var invuln = 0f
    var over = false
    var started = false
    var message = ""
    var messageT = 0f
    var nextStop = 0
    val objs = ArrayList<Obj>()
    val buildings = ArrayList<Building>()
    private var spawnZ = 60f
    private var stopEvery = 0f

    init {
        var z = 4f
        for (side in listOf(-1, 1)) { z = 4f; while (z < FAR + 40) { buildings += newBuilding(z, side); z += buildings.last().depth + 2f + rnd.nextFloat() * 3 } }
    }

    private fun newBuilding(z: Float, side: Int) = Building(z, 10f + rnd.nextFloat() * 16f, 8f + rnd.nextFloat() * 22f, side, rnd.nextFloat(), rnd.nextInt())

    fun curve(z: Float): Float = (sin(dist / 180f) * 0.9f + sin(dist / 67f) * 0.35f) * z * z / 420f

    fun move(dir: Int) { if (!over) { lane = (lane + dir).coerceIn(0, 2); if (!started) started = true } }

    fun step(dt: Float, onCrash: () -> Unit) {
        if (!started || over) return
        speed = (speed + dt * 0.22f).coerceAtMost(38f)
        val dz = speed * dt
        dist += dz
        scoreAcc += dz * 0.5f
        if (scoreAcc >= 1f) { score += scoreAcc.toInt(); scoreAcc -= scoreAcc.toInt() }
        laneX += ((lane - 1) * LANE_W - laneX) * (1f - kotlin.math.exp(-dt * 12f))
        invuln = (invuln - dt).coerceAtLeast(0f)
        messageT = (messageT - dt).coerceAtLeast(0f)

        objs.forEach { it.z -= dz }
        buildings.forEach { it.z -= dz }
        buildings.filter { it.z + it.depth < 0f }.forEach { b ->
            val far = buildings.filter { it.side == b.side }.maxOf { it.z + it.depth }
            buildings.remove(b); buildings += newBuilding(far + 2f + rnd.nextFloat() * 3f, b.side)
        }
        spawnZ -= dz
        while (spawnZ < FAR) { spawnRow(spawnZ + 20f); spawnZ += 22f + rnd.nextFloat() * 16f - (speed - 14f) * 0.15f }
        stopEvery += dz

        val playerLane = ((laneX / LANE_W) + 1f)
        for (o in objs) {
            if (o.hit) continue
            val near = o.z in (PLAYER_Z - 1.5f)..(PLAYER_Z + 2.5f)
            val sameLane = abs(o.lane - playerLane) < 0.55f
            when (o.kind) {
                Kind.CAR, Kind.BARRIER -> if (near && sameLane && invuln == 0f) {
                    o.hit = true; lives--; invuln = 1.6f; speed *= 0.7f; onCrash()
                    flash(if (lives > 0) "Ütközés! Még $lives élet" else "Vége a járatnak")
                    if (lives <= 0) over = true
                }
                Kind.TICKET -> if (near && sameLane) { o.hit = true; tickets++; score += 25 }
                Kind.STOP -> if (o.z < PLAYER_Z && !o.hit) {
                    o.hit = true
                    if (lane == 2) { val n = 2 + rnd.nextInt(6); passengers += n; score += 60 + n * 10; flash("${o.label}: $n utas felszállt! +${60 + n * 10}") }
                    else flash("Lekésted a megállót: ${o.label}")
                    nextStop++
                }
            }
        }
        objs.removeAll { it.z < 0.5f }
    }

    private fun flash(m: String) { message = m; messageT = 2.2f }

    private fun spawnRow(z: Float) {
        if (stopEvery > 420f) {
            stopEvery = 0f
            objs += Obj(z, 2, Kind.STOP, Color(0xFF2F5DA8), stopNames.getOrElse(nextStop % stopNames.size.coerceAtLeast(1)) { "Megálló" })
            return
        }
        // legalább egy sáv mindig szabad
        val free = rnd.nextInt(3)
        val blockers = (0..2).filter { it != free }.shuffled(rnd).take(if (speed > 24f && rnd.nextFloat() < 0.45f) 2 else 1)
        blockers.forEach { l ->
            if (rnd.nextFloat() < 0.75f) objs += Obj(z + rnd.nextFloat() * 6f, l, Kind.CAR, carColors.random(rnd))
            else objs += Obj(z, l, Kind.BARRIER, Color(0xFFFF6B00))
        }
        if (rnd.nextFloat() < 0.6f) for (k in 0 until 3) objs += Obj(z + 6f + k * 5f, free, Kind.TICKET, Color(0xFFFFC300))
    }

    val nextStopName get() = stopNames.getOrElse(nextStop % stopNames.size.coerceAtLeast(1)) { "" }

    companion object {
        val carColors = listOf(Color(0xFFECECEC), Color(0xFF3A3F48), Color(0xFFB3261E), Color(0xFF2E6FD8), Color(0xFF7A7F87), Color(0xFF1E7F55))
    }
}

@Composable
fun RunnerGameScreen(nav: Nav) {
    Column(Modifier.fillMaxSize()) {
        AppTopBar("Éjszakai járat", onBack = nav::back)
        WaitingBanner()
        WithTimetable { tt -> Runner(tt) }
    }
}

@Composable
private fun Runner(tt: TimetableState.Ready) {
    val c = appContainer()
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var vehicle by remember { mutableStateOf(RunnerVehicle.BUS) }
    var round by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { c.db.games().stat(Games.RUNNER)?.let { best = it.best } }
    val night = remember { ZonedDateTime.now(BUDAPEST).hour.let { it >= 19 || it < 6 } }
    val world = remember(round) {
        val t = tt.index.tt
        val p = t.patterns.filter { t.routes[it.routeIndex].mode.name in setOf("BUS", "TRAM", "TROLLEY", "NIGHT_BUS") && it.stops.size > 10 }.randomOrNull()
        RunnerWorld(p?.stops?.map { t.stops.names[it] }?.distinct() ?: listOf("Megálló"))
    }
    var frame by remember { mutableLongStateOf(0L) }
    var recorded by remember(round) { mutableStateOf(false) }
    var started by remember(round) { mutableStateOf(false) }
    fun move(dir: Int) { world.move(dir); if (world.started) started = true; frame++ }

    LaunchedEffect(world, started) {
        var last = 0L
        while (world.started && !world.over) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.05f)
                last = now
                world.step(dt) { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                frame = now
            }
        }
        if (world.over && !recorded) {
            recorded = true
            if (world.score > best) best = world.score
            scope.launch { c.games.recordGame(Games.RUNNER, world.score) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            IosSegmented(RunnerVehicle.entries, vehicle, { it.label }) { vehicle = it; round++ }
        }
        Box(
            Modifier.weight(1f).fillMaxWidth()
                .semantics { contentDescription = "3D játéktér: koppints balra vagy jobbra a sávváltáshoz" }
                .pointerInput(world) {
                    detectTapGestures { p -> move(if (p.x < size.width / 2) -1 else 1) }
                }
                .pointerInput(world) {
                    var acc = 0f
                    detectHorizontalDragGestures(onDragEnd = { acc = 0f }) { _, d ->
                        acc += d
                        if (abs(acc) > 60f) { move(if (acc > 0) 1 else -1); acc = 0f }
                    }
                },
        ) {
            // A `frame` olvasása miatt a kijelző (HUD) és a rajz képkockánként frissül.
            val tick = frame
            Canvas(Modifier.fillMaxSize().clipToBounds()) {
                if (tick >= 0) drawWorld(world, vehicle, night)
            }
            // Egykezes vezérlés jelzése az alsó részen (a koppintás a képernyő felein működik).
            if (started && !world.over) Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("◀", "▶").forEach { a ->
                    Surface(shape = androidx.compose.foundation.shape.CircleShape, color = Color.White.copy(alpha = 0.12f)) {
                        Text(a, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.headlineMedium,
                            modifier = Modifier.padding(horizontal = 26.dp, vertical = 18.dp))
                    }
                }
            }
            // HUD
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Hud("${world.score}", "pont")
                Hud("${(world.speed * 3.6f).toInt()}", "km/h")
                Hud("🎫 ${world.tickets}", "jegy")
                Spacer(Modifier.weight(1f))
                Text("❤".repeat(world.lives.coerceAtLeast(0)) + "♡".repeat((3 - world.lives).coerceIn(0, 3)),
                    color = Color(0xFFFF453A), style = MaterialTheme.typography.titleLarge)
            }
            if (world.started && !world.over) Surface(color = Color.Black.copy(alpha = 0.45f), shape = MaterialTheme.shapes.small,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 64.dp)) {
                Text("Következő megálló: ${world.nextStopName} — a jobb sávban állj meg!", color = Color.White,
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
            }
            if (world.messageT > 0f) Text(world.message, color = Color.White, style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(24.dp))
            if (!world.started) Overlay("Éjszakai járat",
                "Koppints balra/jobbra vagy húzd az ujjad a sávváltáshoz.\nKerüld az autókat, gyűjtsd a jegyeket, és a megállóknál légy a jobb sávban!",
                if (best > 0) "Rekord: $best pont" else null, "Indulás") { world.started = true; started = true; frame++ }
            if (world.over) Overlay(if (world.score >= best) "Új rekord! 🏆" else "Vége a járatnak",
                "${world.passengers} utas · ${world.tickets} jegy · ${(world.dist / 1000f).let { "%.1f".format(it) }} km",
                "${world.score} pont", "Új járat") { round++ }
        }
    }
}

@Composable
private fun Hud(value: String, unit: String) {
    Surface(color = Color.Black.copy(alpha = 0.45f), shape = MaterialTheme.shapes.small) {
        Row(Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = Alignment.Bottom) {
            Text(value, color = Color.White, style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.width(3.dp))
            Text(unit, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun Overlay(title: String, text: String, extra: String?, button: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.96f),
            shadowElevation = 10.dp, modifier = Modifier.padding(28.dp)) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                if (extra != null) { Spacer(Modifier.height(10.dp)); Text(extra, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.height(16.dp))
                PrimaryButton(button, onClick, Modifier.width(200.dp))
            }
        }
    }
}

// ---------------------------------------------------------------- 3D kirajzolás

private class Proj(val w: Float, val h: Float, val world: RunnerWorld) {
    val f = w * 1.15f
    val horizon = h * 0.27f
    val camX = world.laneX * 0.55f
    fun x(x: Float, z: Float) = w / 2 + (x - camX + world.curve(z)) * f / z
    fun y(y: Float, z: Float) = horizon + (CAM_H - y) * f / z
}

private fun DrawScope.quad(a: Offset, b: Offset, c: Offset, d: Offset, color: Color) {
    drawPath(Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }, color)
}

/** Téglatest kirajzolása (hátlap, oldal, tető) — egyszerű, gyors „3D”. */
private fun DrawScope.box(p: Proj, cx: Float, z: Float, wid: Float, hei: Float, len: Float, front: Color, side: Color, top: Color, y0: Float = 0f) {
    val z1 = z.coerceAtLeast(0.6f); val z2 = z + len
    val l = cx - wid / 2; val r = cx + wid / 2
    // oldallap (a kamera felé eső oldal)
    val sideX = if (cx > p.camX) l else r
    quad(Offset(p.x(sideX, z1), p.y(y0, z1)), Offset(p.x(sideX, z2), p.y(y0, z2)), Offset(p.x(sideX, z2), p.y(y0 + hei, z2)), Offset(p.x(sideX, z1), p.y(y0 + hei, z1)), side)
    // tető
    quad(Offset(p.x(l, z1), p.y(y0 + hei, z1)), Offset(p.x(r, z1), p.y(y0 + hei, z1)), Offset(p.x(r, z2), p.y(y0 + hei, z2)), Offset(p.x(l, z2), p.y(y0 + hei, z2)), top)
    // hátlap (felénk néz)
    quad(Offset(p.x(l, z1), p.y(y0, z1)), Offset(p.x(r, z1), p.y(y0, z1)), Offset(p.x(r, z1), p.y(y0 + hei, z1)), Offset(p.x(l, z1), p.y(y0 + hei, z1)), front)
}

private fun shade(c: Color, k: Float) = Color(c.red * k, c.green * k, c.blue * k, c.alpha)

private fun fog(c: Color, z: Float, fogColor: Color): Color {
    val t = (z / FAR).coerceIn(0f, 1f) * 0.85f
    return Color(c.red + (fogColor.red - c.red) * t, c.green + (fogColor.green - c.green) * t, c.blue + (fogColor.blue - c.blue) * t, c.alpha)
}

private fun DrawScope.drawWorld(world: RunnerWorld, veh: RunnerVehicle, night: Boolean) {
    val w = size.width; val h = size.height
    val p = Proj(w, h, world)
    val skyTop = if (night) Color(0xFF0B1026) else Color(0xFF6FB3F0)
    val skyBottom = if (night) Color(0xFF3A2C5A) else Color(0xFFCFE6FA)
    val fogC = skyBottom
    drawRect(Brush.verticalGradient(listOf(skyTop, skyBottom), endY = p.horizon))
    if (night) {
        val r = Random(7); repeat(40) { drawCircle(Color.White.copy(alpha = 0.6f), 1.5f, Offset(r.nextFloat() * w, r.nextFloat() * p.horizon * 0.8f)) }
        drawCircle(Color(0xFFFFF4D6), 22f, Offset(w * 0.8f, p.horizon * 0.3f))
    } else drawCircle(Color(0xFFFFF7C2), 30f, Offset(w * 0.78f, p.horizon * 0.35f))
    // távoli városkép (parallaxis a kanyarral)
    val sky = Path().apply {
        val shift = (world.curve(FAR) * 0.02f) % 60f
        moveTo(0f, p.horizon)
        var x = -60f + shift; var i = 0
        while (x < w + 60) { val hh = 18f + ((i * 37) % 40); lineTo(x, p.horizon - hh); lineTo(x + 34f, p.horizon - hh); x += 34f; i++ }
        lineTo(w, p.horizon); close()
    }
    drawPath(sky, if (night) Color(0xFF1C1F35) else Color(0xFF9FB6CE))
    // talaj
    drawRect(if (night) Color(0xFF14161C) else Color(0xFF7D8A6E), Offset(0f, p.horizon), Size(w, h - p.horizon))

    // út sávokban (távolról közelre), mozgó csíkozás a sebességérzethez
    var z = FAR
    while (z > 1f) {
        val seg = if (z < 24f) 2f else 4f // közel finomabb felbontás
        val z2 = z + 0.15f; val z1 = (z - seg).coerceAtLeast(1f)
        val stripe = floor((z1 + world.dist) / 4f).toInt() % 2 == 0
        val roadL = -LANE_W * 1.5f; val roadR = LANE_W * 1.5f
        val asph = fog(if (night) (if (stripe) Color(0xFF2A2D35) else Color(0xFF262930)) else (if (stripe) Color(0xFF5E636D) else Color(0xFF585D66)), z1, fogC)
        quad(Offset(p.x(roadL - 1.2f, z1), p.y(0f, z1)), Offset(p.x(roadR + 1.2f, z1), p.y(0f, z1)), Offset(p.x(roadR + 1.2f, z2), p.y(0f, z2)), Offset(p.x(roadL - 1.2f, z2), p.y(0f, z2)),
            fog(if (stripe) Color(0xFFB3261E) else Color(0xFFEDEDED), z1, fogC))
        quad(Offset(p.x(roadL, z1), p.y(0f, z1)), Offset(p.x(roadR, z1), p.y(0f, z1)), Offset(p.x(roadR, z2), p.y(0f, z2)), Offset(p.x(roadL, z2), p.y(0f, z2)), asph)
        if (stripe) for (lx in listOf(-LANE_W / 2, LANE_W / 2)) {
            quad(Offset(p.x(lx - 0.08f, z1), p.y(0f, z1)), Offset(p.x(lx + 0.08f, z1), p.y(0f, z1)), Offset(p.x(lx + 0.08f, z2), p.y(0f, z2)), Offset(p.x(lx - 0.08f, z2), p.y(0f, z2)),
                fog(Color(0xFFF2F2F2), z1, fogC))
        }
        // villamos sín a középső sávban
        if (veh == RunnerVehicle.TRAM) for (rx in listOf(-0.72f, 0.72f)) {
            quad(Offset(p.x(rx - 0.05f, z1), p.y(0f, z1)), Offset(p.x(rx + 0.05f, z1), p.y(0f, z1)), Offset(p.x(rx + 0.05f, z2), p.y(0f, z2)), Offset(p.x(rx - 0.05f, z2), p.y(0f, z2)),
                fog(Color(0xFF9AA0AA), z1, fogC))
        }
        z -= seg
    }

    // épületek, tárgyak távolról közelre
    data class D(val z: Float, val draw: () -> Unit)
    val list = ArrayList<D>()
    for (b in world.buildings) if (b.z < FAR && b.z > 1.5f) list += D(b.z) {
        val cx = b.side * (LANE_W * 1.5f + 6f + 5f)
        val base = Color(0.35f + b.tone * 0.2f, 0.33f + b.tone * 0.15f, 0.38f + b.tone * 0.12f)
        val col = if (night) shade(base, 0.45f) else base
        box(p, cx, b.z, 10f, b.height, b.depth, fog(col, b.z, fogC), fog(shade(col, 0.78f), b.z, fogC), fog(shade(col, 1.15f), b.z, fogC))
        // ablakok a hátlapon
        if (b.z in 2f..120f) {
            val r = Random(b.seed)
            var wy = 2f
            while (wy < b.height - 2f) {
                var wx = -3.5f
                while (wx < 3.6f) {
                    if (r.nextFloat() < (if (night) 0.45f else 0.8f)) {
                        val lit = if (night) Color(0xFFFFD27A) else Color(0xFF9EC4E6)
                        val zz = b.z.coerceAtLeast(0.6f)
                        drawRect(fog(lit, b.z, fogC), Offset(p.x(cx + wx, zz), p.y(wy + 1.4f, zz)),
                            Size((1.2f * p.f / zz), (1.4f * p.f / zz)))
                    }
                    wx += 2.4f
                }
                wy += 3.2f
            }
        }
    }
    // utcai lámpák
    var lz = (16f - (world.dist % 16f))
    while (lz < FAR) {
        val zz = lz
        list += D(zz) {
            for (sx in listOf(-1, 1)) {
                val x = sx * (LANE_W * 1.5f + 1.8f)
                drawLine(fog(Color(0xFF6B7280), zz, fogC), Offset(p.x(x, zz), p.y(0f, zz)), Offset(p.x(x, zz), p.y(6f, zz)), (0.18f * p.f / zz).coerceAtLeast(1f))
                if (night && zz > 10f) drawCircle(Color(0xFFFFE6A3).copy(alpha = (1f - zz / FAR) * 0.25f), (1.4f * p.f / zz).coerceAtMost(w * 0.06f), Offset(p.x(x, zz), p.y(6f, zz)))
                drawCircle(fog(Color(0xFFFFF2C9), zz, fogC), (0.3f * p.f / zz).coerceAtLeast(1.5f), Offset(p.x(x, zz), p.y(6f, zz)))
            }
        }
        lz += 16f
    }
    for (o in world.objs) if (o.z < FAR && o.z > 0.8f && !(o.hit && o.kind == Kind.TICKET)) list += D(o.z) {
        val x = (o.lane - 1) * LANE_W
        when (o.kind) {
            Kind.CAR -> {
                box(p, x, o.z, 1.9f, 1.0f, 4.2f, fog(o.color, o.z, fogC), fog(shade(o.color, 0.75f), o.z, fogC), fog(shade(o.color, 1.1f), o.z, fogC), 0.3f)
                box(p, x, o.z + 1.2f, 1.6f, 0.6f, 2.0f, fog(Color(0xFF2B3440), o.z, fogC), fog(Color(0xFF222932), o.z, fogC), fog(shade(o.color, 1.05f), o.z, fogC), 1.3f)
                val zz = o.z.coerceAtLeast(0.6f)
                for (s in listOf(-0.7f, 0.7f)) drawCircle(Color(0xFFFF2D2D).copy(alpha = if (night) 0.95f else 0.8f), (0.16f * p.f / zz).coerceAtLeast(1.2f), Offset(p.x(x + s, zz), p.y(0.8f, zz)))
            }
            Kind.BARRIER -> {
                box(p, x, o.z, 2.8f, 1.1f, 0.4f, fog(Color(0xFFFF6B00), o.z, fogC), fog(Color(0xFFCC5500), o.z, fogC), fog(Color(0xFFFFFFFF), o.z, fogC))
                val zz = o.z.coerceAtLeast(0.6f)
                for (k in 0..2) drawRect(Color.White, Offset(p.x(x - 1.2f + k * 0.9f, zz), p.y(0.9f, zz)), Size(0.4f * p.f / zz, 0.5f * p.f / zz))
            }
            Kind.TICKET -> {
                val zz = o.z; val cx = p.x(x, zz); val cy = p.y(1.3f + sin((zz + world.dist) / 3f) * 0.2f, zz)
                val s = 0.45f * p.f / zz
                drawCircle(Color(0xFFFFD60A).copy(alpha = 0.25f), s * 1.8f, Offset(cx, cy))
                quad(Offset(cx, cy - s), Offset(cx + s * 0.7f, cy), Offset(cx, cy + s), Offset(cx - s * 0.7f, cy), fog(Color(0xFFFFC300), zz, fogC))
            }
            Kind.STOP -> {
                val zz = o.z; val sx = LANE_W * 1.5f + 1.2f
                drawLine(Color(0xFFDDDDDD), Offset(p.x(sx, zz), p.y(0f, zz)), Offset(p.x(sx, zz), p.y(3.2f, zz)), (0.12f * p.f / zz).coerceAtLeast(1f))
                val s = 0.8f * p.f / zz
                drawRect(fog(Color(0xFF2F5DA8), zz, fogC), Offset(p.x(sx, zz) - s / 2, p.y(3.6f, zz)), Size(s, s * 0.8f))
                // utasok a járdán
                for (k in 0..2) drawCircle(fog(Color(0xFFE8B98F), zz, fogC), 0.25f * p.f / zz, Offset(p.x(sx + 0.8f + k * 0.7f, zz), p.y(1.6f, zz)))
                // fényes sáv a jobb oldali sávban, hogy látszódjon a cél
                quad(Offset(p.x(LANE_W * 0.5f, zz), p.y(0.01f, zz)), Offset(p.x(LANE_W * 1.5f, zz), p.y(0.01f, zz)),
                    Offset(p.x(LANE_W * 1.5f, zz + 6f), p.y(0.01f, zz + 6f)), Offset(p.x(LANE_W * 0.5f, zz + 6f), p.y(0.01f, zz + 6f)),
                    Color(0xFFFFD60A).copy(alpha = 0.35f))
            }
        }
    }
    list.sortByDescending { it.z }
    list.forEach { it.draw() }

    // a játékos járműve
    val blink = world.invuln > 0f && ((world.invuln * 10).toInt() % 2 == 0)
    if (!blink) {
        val x = world.laneX
        val len = if (veh == RunnerVehicle.TRAM) 16f else 11f
        box(p, x, PLAYER_Z, 2.55f, 2.9f, len, veh.body, shade(veh.body, 0.78f), veh.roof, 0.35f)
        val zz = PLAYER_Z
        // oldalsó ablaksor (felülről, a tető szélén látszik) és tetőklíma
        // csak a kamera felőli oldal látszik
        val sd = if (x > p.camX) -1.28f else 1.28f
        if (abs(x - p.camX) > 0.3f) quad(
            Offset(p.x(x + sd, zz + 1f), p.y(2.35f, zz + 1f)), Offset(p.x(x + sd, zz + len - 1f), p.y(2.35f, zz + len - 1f)),
            Offset(p.x(x + sd, zz + len - 1f), p.y(3.05f, zz + len - 1f)), Offset(p.x(x + sd, zz + 1f), p.y(3.05f, zz + 1f)), Color(0xFF1B232E))
        box(p, x, zz + len * 0.35f, 1.3f, 0.3f, 2.2f, shade(veh.roof, 0.9f), shade(veh.roof, 0.7f), Color(0xFFDDE2E8), 3.25f)
        // hátsó ablak és lámpák
        drawRect(Color(0xFF1B232E), Offset(p.x(x - 1.0f, zz), p.y(2.9f, zz)), Size(2.0f * p.f / zz, 1.2f * p.f / zz))
        for (s in listOf(-1.0f, 0.75f)) drawRect(Color(0xFFFF3B30), Offset(p.x(x + s, zz), p.y(1.0f, zz)), Size(0.25f * p.f / zz, 0.35f * p.f / zz))
        drawRect(Color(0xFF111111), Offset(p.x(x - 0.6f, zz), p.y(0.75f, zz)), Size(1.2f * p.f / zz, 0.3f * p.f / zz))
        if (veh.hasPole) {
            val top = p.y(3.25f, zz + 3f)
            drawLine(Color(0xFF2B2B2B), Offset(p.x(x, zz + 3f), top), Offset(p.x(x + 0.2f, zz + 7f), p.y(5.6f, zz + 7f)), 5f)
            if (veh == RunnerVehicle.TROLLEY) drawLine(Color(0xFF2B2B2B), Offset(p.x(x - 0.4f, zz + 3f), top), Offset(p.x(x - 0.2f, zz + 7f), p.y(5.6f, zz + 7f)), 5f)
        }
    }
    // felsővezeték (villamos/troli)
    if (veh.hasPole) {
        var wz = FAR
        val pts = ArrayList<Offset>()
        while (wz > 6f) { pts += Offset(p.x(world.laneX + 0.2f, wz), p.y(5.6f, wz)); wz -= 6f }
        for (i in 0 until pts.size - 1) drawLine(Color(0xFF3A3A3A).copy(alpha = 0.8f), pts[i], pts[i + 1], 2f)
    }
}
