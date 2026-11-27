package hu.bkkmenetrend.ui.map

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import hu.bkkmenetrend.BuildConfig
import hu.bkkmenetrend.core.Mode
import hu.bkkmenetrend.ui.theme.LocalDarkTheme
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory as P
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.LineString
import org.maplibre.geojson.Point
import java.io.File

data class MapStop(val key: String, val name: String, val lat: Double, val lon: Double, val color: Int, val selected: Boolean = false)
data class MapLine(val color: Int, val lats: DoubleArray, val lons: DoubleArray, val dashed: Boolean = false)
data class MapVehicle(
    val id: String, val lat: Double, val lon: Double, val bearing: Float?,
    val color: Int, val textColor: Int, val label: String, val mode: Mode,
    /** Menetrend alapján becsült (nem élő) helyzet — másképp jelöljük. */
    val estimated: Boolean = false,
)

/** Kamerakérés: a `token` változásakor a térkép odaugrik. */
data class CameraRequest(val lat: Double, val lon: Double, val zoom: Double = 15.0, val token: Int = 0,
                         val bounds: List<Pair<Double, Double>>? = null)

val BUDAPEST_CENTER = CameraRequest(47.4979, 19.0402, 12.0)

private class MapHolder {
    var map: MapLibreMap? = null
    var style: Style? by mutableStateOf(null)
    var usingFallback = false
    var dark = false
    var enable3d = false
    var offlinePath = ""
    var note: (String?) -> Unit = {}
    var lastCameraToken = Int.MIN_VALUE
    val images = HashSet<String>()
    var lastVehicles: List<MapVehicle> = emptyList()
}

/**
 * MapLibre térkép OpenFreeMap (OpenStreetMap) alaptérképpel. Kulcs és regisztráció nem kell.
 * Ha az alaptérkép nem tölthető be (offline, nincs gyorsítótár), egyszerű háttérre vált,
 * a megállók és útvonalak (BKK adatok) ekkor is láthatók.
 */
@SuppressLint("MissingPermission")
@Composable
fun TransitMap(
    modifier: Modifier = Modifier,
    camera: CameraRequest,
    stops: List<MapStop> = emptyList(),
    lines: List<MapLine> = emptyList(),
    vehicles: List<MapVehicle> = emptyList(),
    me: Pair<Double, Double>? = null,
    enable3d: Boolean = false,
    offlineMapPath: String = "",
    onStopClick: (String) -> Unit = {},
    onVehicleClick: (String) -> Unit = {},
    onCameraIdle: (lat: Double, lon: Double, zoom: Double) -> Unit = { _, _, _ -> },
    /** Az iránytű felső távolsága (teljes képernyős térképen a felső gombsor alá/mellé kerül). */
    compassTop: androidx.compose.ui.unit.Dp = 8.dp,
) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val compassTopPx = with(density) { compassTop.roundToPx() }
    val compassRightPx = with(density) { 12.dp.roundToPx() }
    val context = LocalContext.current
    val dark = LocalDarkTheme.current
    val holder = remember { MapHolder() }
    var basemapNote by remember { mutableStateOf<String?>(null) }
    val stopClick by rememberUpdatedState(onStopClick)
    val vehicleClick by rememberUpdatedState(onVehicleClick)
    val idle by rememberUpdatedState(onCameraIdle)

    if (!MapSupport.enabled) { MapPlaceholder(modifier); return }
    val mapView = remember {
        runCatching { MapView(context) }.getOrNull()?.apply {
            onCreate(null)
            var triedLight = false
            addOnDidFailLoadingMapListener {
                val map = holder.map ?: return@addOnDidFailLoadingMapListener
                if (holder.usingFallback) return@addOnDidFailLoadingMapListener
                if (holder.dark && !triedLight) {
                    // A sötét stílus nem érhető el: világos alaptérképpel próbálkozunk.
                    triedLight = true
                    map.setStyle(Style.Builder().fromUri(BuildConfig.MAP_STYLE_LIGHT)) { onStyle(context, holder, it, holder.dark, holder.enable3d) }
                } else {
                    holder.usingFallback = true
                    holder.note("Alaptérkép offline nem érhető el")
                    map.setStyle(Style.Builder().fromJson(fallbackStyle(holder.dark, holder.offlinePath))) {
                        onStyle(context, holder, it, holder.dark, false)
                    }
                }
            }
            getMapAsync { map ->
                holder.map = map
                map.uiSettings.isLogoEnabled = false
                map.uiSettings.isAttributionEnabled = true
                map.uiSettings.isCompassEnabled = true
                map.uiSettings.setCompassMargins(0, compassTopPx, compassRightPx, 0)
                map.uiSettings.isRotateGesturesEnabled = true
                map.setMinZoomPreference(9.0)
                map.cameraPosition = CameraPosition.Builder().target(LatLng(camera.lat, camera.lon)).zoom(camera.zoom).build()
                map.addOnCameraIdleListener {
                    update3d(holder)
                    val p = map.cameraPosition
                    p.target?.let { idle(it.latitude, it.longitude, p.zoom) }
                }
                map.addOnMapClickListener { point ->
                    val sp = map.projection.toScreenLocation(point)
                    val v = map.queryRenderedFeatures(RectF(sp.x - 20, sp.y - 20, sp.x + 20, sp.y + 20), "veh-icons", "veh-3d-layer", "veh-3d-metro").firstOrNull()
                    if (v != null) { vehicleClick(v.getStringProperty("id")); return@addOnMapClickListener true }
                    val box = RectF(sp.x - 24, sp.y - 24, sp.x + 24, sp.y + 24)
                    val f = map.queryRenderedFeatures(box, "stops-circle").firstOrNull()
                    if (f != null) { stopClick(f.getStringProperty("key")); true } else false
                }
            }
        }
    }
    if (mapView == null) { MapPlaceholder(modifier); return }

    // Stílus betöltése (online stílus, hiba esetén helyi tartalék).
    holder.note = { basemapNote = it }
    LaunchedEffect(dark, offlineMapPath) {
        holder.dark = dark; holder.offlinePath = offlineMapPath; holder.enable3d = enable3d
        mapView.getMapAsync { map ->
            holder.usingFallback = false
            holder.style = null
            if (offlineMapPath.isNotBlank() && File(offlineMapPath).exists()) {
                holder.usingFallback = true
                basemapNote = "Offline térképfájl"
                map.setStyle(Style.Builder().fromJson(fallbackStyle(dark, offlineMapPath))) { onStyle(context, holder, it, dark, false) }
            } else {
                basemapNote = null
                map.setStyle(Style.Builder().fromUri(if (dark) BuildConfig.MAP_STYLE_DARK else BuildConfig.MAP_STYLE_LIGHT)) {
                    onStyle(context, holder, it, dark, enable3d)
                }
            }
        }
    }

    // Adatok frissítése.
    LaunchedEffect(stops, lines, vehicles, me, holder.style) {
        mapView.getMapAsync { _ -> holder.style?.let { applyData(context, holder, it, stops, lines, vehicles, me) } }
    }
    LaunchedEffect(enable3d, holder.style) {
        holder.enable3d = enable3d
        mapView.getMapAsync { map ->
            holder.style?.let { set3d(it, enable3d && !holder.usingFallback, dark) }
            map.animateCamera(CameraUpdateFactory.tiltTo(if (enable3d) 50.0 else 0.0), 400)
        }
    }
    LaunchedEffect(camera) {
        mapView.getMapAsync { map ->
            if (holder.lastCameraToken == camera.token) return@getMapAsync
            holder.lastCameraToken = camera.token
            val b = camera.bounds
            if (b != null && b.size >= 2) {
                val bounds = LatLngBounds.Builder().apply { b.forEach { include(LatLng(it.first, it.second)) } }.build()
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 80), 500)
            } else {
                map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(camera.lat, camera.lon), camera.zoom), 500)
            }
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mapView.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mapView.onResume()
        onDispose {
            lifecycle.removeObserver(obs)
            mapView.onPause(); mapView.onStop(); mapView.onDestroy()
        }
    }

    Box(modifier.semantics { contentDescription = "Térkép megállókkal és útvonalakkal" }) {
        AndroidView({ mapView }, Modifier.matchParentSize())
        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
        ) {
            Text(
                (basemapNote?.let { "$it · " } ?: "") + "© OpenFreeMap © OpenMapTiles © OpenStreetMap · BKK",
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

private fun onStyle(context: Context, h: MapHolder, style: Style, dark: Boolean, enable3d: Boolean) {
    h.images.clear()
    style.addSource(GeoJsonSource("lines"))
    style.addSource(GeoJsonSource("stops"))
    style.addSource(GeoJsonSource("vehicles"))
    style.addSource(GeoJsonSource("me"))
    style.addLayer(LineLayer("lines-casing", "lines").withProperties(
        P.lineColor(if (dark) "#111318" else "#FFFFFF"), P.lineWidth(7f), P.lineCap(Property.LINE_CAP_ROUND),
        P.lineJoin(Property.LINE_JOIN_ROUND), P.lineOpacity(0.9f),
    ))
    style.addLayer(LineLayer("lines-main", "lines").withProperties(
        P.lineColor(Expression.get("color")), P.lineWidth(4.5f), P.lineCap(Property.LINE_CAP_ROUND),
        P.lineJoin(Property.LINE_JOIN_ROUND),
    ))
    style.addLayer(CircleLayer("stops-circle", "stops").withProperties(
        P.circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(),
            Expression.stop(11, 2.5f), Expression.stop(15, 6f), Expression.stop(18, 9f))),
        P.circleColor(if (dark) "#1A1C22" else "#FFFFFF"),
        P.circleStrokeColor(Expression.get("color")),
        P.circleStrokeWidth(Expression.switchCase(Expression.get("selected"), Expression.literal(4f), Expression.literal(2.5f))),
        P.circlePitchAlignment(Property.CIRCLE_PITCH_ALIGNMENT_MAP),
    ))
    if (style.json.contains("glyphs")) {
        style.addLayer(SymbolLayer("stops-label", "stops").withProperties(
            P.textField(Expression.get("name")), P.textSize(11.5f), P.textOffset(arrayOf(0f, 1.3f)),
            P.textAnchor(Property.TEXT_ANCHOR_TOP), P.textOptional(true),
            P.textColor(if (dark) "#E3E4E9" else "#33363D"), P.textHaloColor(if (dark) "#111318" else "#FFFFFF"), P.textHaloWidth(1.5f),
        ).withFilter(Expression.gte(Expression.zoom(), Expression.literal(15.5))))
    }
    // Közeli nézet: részletes 3D járműmodellek (VehicleModel) egyetlen extrúziós rétegben.
    style.addSource(GeoJsonSource("veh-3d"))
    style.addLayer(FillExtrusionLayer("veh-3d-layer", "veh-3d").withProperties(
        P.fillExtrusionColor(Expression.get("c")),
        P.fillExtrusionBase(Expression.get("base")),
        P.fillExtrusionHeight(Expression.get("top")),
        P.fillExtrusionOpacity(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(15.3, 0f), Expression.stop(15.9, 1f))),
        P.fillExtrusionVerticalGradient(true),
    ).withFilter(Expression.neq(Expression.get("metro"), Expression.literal(true))).also { it.minZoom = 15.3f })
    // A metró a föld alatt jár: áttetszően rajzoljuk, mintha „átlátszana” a felszínen.
    style.addLayer(FillExtrusionLayer("veh-3d-metro", "veh-3d").withProperties(
        P.fillExtrusionColor(Expression.get("c")),
        P.fillExtrusionBase(Expression.get("base")),
        P.fillExtrusionHeight(Expression.get("top")),
        P.fillExtrusionOpacity(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(15.3, 0f), Expression.stop(15.9, 0.55f))),
    ).withFilter(Expression.eq(Expression.get("metro"), Expression.literal(true))).also { it.minZoom = 15.3f })
    style.addLayer(SymbolLayer("veh-icons", "vehicles").withProperties(
        P.iconImage(Expression.get("img")), P.iconAllowOverlap(true), P.iconIgnorePlacement(true),
        P.iconRotate(Expression.get("bearing")), P.iconRotationAlignment(Property.ICON_ROTATION_ALIGNMENT_MAP),
        P.iconPitchAlignment(if (enable3d) Property.ICON_PITCH_ALIGNMENT_MAP else Property.ICON_PITCH_ALIGNMENT_VIEWPORT),
        P.iconSize(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(11, 0.55f), Expression.stop(16, 1f))),
        // távolról a számos jelvény, közelről (3D testek mellett) elhalványul
        P.iconOpacity(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(15.6, 1f), Expression.stop(16.4, 0f))),
    ).also { it.maxZoom = 16.4f })
    style.addLayer(CircleLayer("me-halo", "me").withProperties(P.circleRadius(16f), P.circleColor("#2F5DA8"), P.circleOpacity(0.18f)))
    style.addLayer(CircleLayer("me-dot", "me").withProperties(
        P.circleRadius(7f), P.circleColor("#2F5DA8"), P.circleStrokeColor("#FFFFFF"), P.circleStrokeWidth(2.5f),
    ))
    h.style = style
    set3d(style, enable3d, dark)
}

/** 3D épületek (OpenMapTiles „building” réteg), ha a stílus tartalmazza. */
private fun set3d(style: Style, on: Boolean, dark: Boolean) {
    val id = "bkk-3d-buildings"
    if (!on) { style.getLayer(id)?.let { style.removeLayer(it) }; return }
    if (style.getLayer(id) != null || style.getSource("openmaptiles") == null) return
    val layer = FillExtrusionLayer(id, "openmaptiles").withSourceLayer("building").withProperties(
        P.fillExtrusionColor(if (dark) "#2A2E36" else "#DDE1E8"),
        P.fillExtrusionHeight(Expression.coalesce(Expression.get("render_height"), Expression.literal(10))),
        P.fillExtrusionBase(Expression.coalesce(Expression.get("render_min_height"), Expression.literal(0))),
        P.fillExtrusionOpacity(0.7f),
    )
    layer.minZoom = 14.5f
    if (style.getLayer("lines-casing") != null) style.addLayerBelow(layer, "lines-casing") else style.addLayer(layer)
}

private fun colorHex(c: Int) = String.format("#%06X", c and 0xFFFFFF)

private fun applyData(
    context: Context, h: MapHolder, style: Style,
    stops: List<MapStop>, lines: List<MapLine>, vehicles: List<MapVehicle>, me: Pair<Double, Double>?,
) {
    if (!style.isFullyLoaded) return
    (style.getSource("lines") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(lines.map { l ->
        Feature.fromGeometry(LineString.fromLngLats(l.lats.indices.map { Point.fromLngLat(l.lons[it], l.lats[it]) })).apply {
            addStringProperty("color", colorHex(l.color))
        }
    }))
    (style.getSource("stops") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(stops.map { s ->
        Feature.fromGeometry(Point.fromLngLat(s.lon, s.lat)).apply {
            addStringProperty("key", s.key); addStringProperty("name", s.name)
            addStringProperty("color", colorHex(s.color)); addBooleanProperty("selected", s.selected)
        }
    }))
    val feats = vehicles.map { v ->
        val img = "veh-${colorHex(v.color)}-${v.label}-${v.bearing != null}-${v.estimated}"
        if (img !in h.images) {
            style.addImage(img, vehicleBitmap(context, v.color, v.textColor, v.label, v.bearing != null, v.estimated))
            h.images += img
        }
        Feature.fromGeometry(Point.fromLngLat(v.lon, v.lat)).apply {
            addStringProperty("id", v.id); addStringProperty("img", img)
            addNumberProperty("bearing", v.bearing ?: 0f)
        }
    }
    (style.getSource("vehicles") as? GeoJsonSource)?.setGeoJson(FeatureCollection.fromFeatures(feats))
    h.lastVehicles = vehicles
    update3d(h)
    (style.getSource("me") as? GeoJsonSource)?.setGeoJson(
        FeatureCollection.fromFeatures(listOfNotNull(me?.let { Feature.fromGeometry(Point.fromLngLat(it.second, it.first)) })),
    )
}

/**
 * Jármű ikon: lekerekített jelvény a vonalszámmal, alatta irány-nyíl, finom árnyékkal
 * (3D nézetben a térképsíkra fektetve térbeli hatást ad).
 */
private fun vehicleBitmap(context: Context, color: Int, textColor: Int, label: String, arrow: Boolean, estimated: Boolean = false): Bitmap {
    val d = context.resources.displayMetrics.density
    val size = (46 * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val cx = size / 2f; val cy = size / 2f
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    if (arrow) {
        p.color = color
        val path = Path().apply {
            moveTo(cx, cy - 22 * d); lineTo(cx - 7 * d, cy - 12 * d); lineTo(cx + 7 * d, cy - 12 * d); close()
        }
        c.drawPath(path, p)
    }
    p.color = 0x55000000
    c.drawCircle(cx + 1.2f * d, cy + 2f * d, 14 * d, p)
    p.color = if (estimated) (color and 0x00FFFFFF) or (0xB0 shl 24) else color
    c.drawCircle(cx, cy, 14 * d, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = 2 * d; p.color = 0xFFFFFFFF.toInt()
    if (estimated) p.pathEffect = android.graphics.DashPathEffect(floatArrayOf(4 * d, 3 * d), 0f)
    c.drawCircle(cx, cy, 14 * d, p)
    p.pathEffect = null
    p.style = Paint.Style.FILL; p.color = textColor
    p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    p.textAlign = Paint.Align.CENTER
    p.textSize = (if (label.length <= 2) 13 else if (label.length == 3) 11 else 9) * d
    c.save()
    // A szöveget mindig olvashatóan tartjuk: a forgatást az ikon egészére a térkép végzi,
    // ezért a feliratot rövid címkével (max. 4 karakter) tartjuk.
    c.drawText(label.take(4), cx, cy + p.textSize / 3, p)
    c.restore()
    return bmp
}

/** Helyi tartalék stílus: egyszínű háttér, vagy importált offline vektoros térkép (MBTiles, OpenMapTiles séma). */
fun fallbackStyle(dark: Boolean, mbtilesPath: String): String {
    val bg = if (dark) "#15171C" else "#EEF0F3"
    if (mbtilesPath.isBlank() || !File(mbtilesPath).exists()) {
        return """{"version":8,"name":"offline","sources":{},"layers":[{"id":"bg","type":"background","paint":{"background-color":"$bg"}}]}"""
    }
    val water = if (dark) "#1D2A3A" else "#CFE0F0"
    val park = if (dark) "#1B2620" else "#E1EEDD"
    val road = if (dark) "#2C3038" else "#FFFFFF"
    val major = if (dark) "#3A3F49" else "#F5F0E6"
    val bld = if (dark) "#22252C" else "#E3E5EA"
    return """
    {"version":8,"name":"offline-mbtiles",
     "sources":{"openmaptiles":{"type":"vector","url":"mbtiles://$mbtilesPath"}},
     "layers":[
      {"id":"bg","type":"background","paint":{"background-color":"$bg"}},
      {"id":"park","type":"fill","source":"openmaptiles","source-layer":"park","paint":{"fill-color":"$park"}},
      {"id":"landcover","type":"fill","source":"openmaptiles","source-layer":"landcover","filter":["in","class","grass","wood"],"paint":{"fill-color":"$park"}},
      {"id":"water","type":"fill","source":"openmaptiles","source-layer":"water","paint":{"fill-color":"$water"}},
      {"id":"building","type":"fill","source":"openmaptiles","source-layer":"building","minzoom":14,"paint":{"fill-color":"$bld"}},
      {"id":"road-minor","type":"line","source":"openmaptiles","source-layer":"transportation","filter":["in","class","minor","service","tertiary"],"paint":{"line-color":"$road","line-width":["interpolate",["linear"],["zoom"],12,0.5,17,8]}},
      {"id":"road-major","type":"line","source":"openmaptiles","source-layer":"transportation","filter":["in","class","primary","secondary","trunk","motorway"],"paint":{"line-color":"$major","line-width":["interpolate",["linear"],["zoom"],10,1,17,12]}}
     ]}
    """.trimIndent()
}

/** A natív térképmotor elérhetősége (teszteken és nem támogatott eszközön kikapcsolható). */
object MapSupport {
    @Volatile var enabled = true
}

@Composable
private fun MapPlaceholder(modifier: Modifier) {
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        Text("Térkép", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun darken(c: Int): Int {
    val r = ((c shr 16) and 0xFF) * 82 / 100; val g = ((c shr 8) and 0xFF) * 82 / 100; val b = (c and 0xFF) * 82 / 100
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

/**
 * A részletes 3D modellek csak közelről (≥15-ös nagyítás) és csak a képernyő környékén
 * lévő járművekre készülnek, így sok jármű esetén is gyors marad a térkép.
 */
private fun update3d(h: MapHolder) {
    val map = h.map ?: return
    val style = h.style ?: return
    if (!style.isFullyLoaded) return
    val src = style.getSource("veh-3d") as? GeoJsonSource ?: return
    val cam = map.cameraPosition
    val target = cam.target
    if (cam.zoom < 15.0 || target == null) { src.setGeoJson(FeatureCollection.fromFeatures(emptyList<Feature>())); return }
    val radius = if (cam.zoom >= 17) 700.0 else 1500.0
    val feats = h.lastVehicles.asSequence()
        .map { it to hu.bkkmenetrend.core.Geo.distance(it.lat, it.lon, target.latitude, target.longitude) }
        .filter { it.second < radius }
        .sortedBy { it.second }.take(80)
        .flatMap { (v, _) -> VehicleModel.build(v.id, v.lat, v.lon, v.bearing, v.mode, colorHex(v.color), colorHex(darken(v.color)), v.label).asSequence() }
        .toList()
    src.setGeoJson(FeatureCollection.fromFeatures(feats))
}
