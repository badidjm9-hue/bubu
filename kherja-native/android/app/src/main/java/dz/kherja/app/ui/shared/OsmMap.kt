package dz.kherja.app.ui.shared

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dz.kherja.app.BuildConfig
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File

/**
 * OpenStreetMap map (osmdroid): free, no API key, no account. Tiles come from the OpenStreetMap standard tile servers, which are
 * meant for light use: before a large launch switch [TILE_SOURCE] to a tile provider (the app code does not change).
 * The "© OpenStreetMap contributors" credit is REQUIRED by the OSM licence and is drawn on every map.
 */
enum class OsmMarkerKind { PICKUP, DROPOFF, DRIVER, USER }

data class OsmMarker(val id: String, val latitude: Double, val longitude: Double, val kind: OsmMarkerKind)

private val TILE_SOURCE = TileSourceFactory.MAPNIK
private var osmConfigured = false

private fun configureOsm(context: Context) {
    if (osmConfigured) return
    val cfg = Configuration.getInstance()
    cfg.userAgentValue = "${context.packageName}/${BuildConfig.VERSION_NAME}" // the OSM tile policy requires an identifying User-Agent
    val base = File(context.cacheDir, "osmdroid")
    cfg.osmdroidBasePath = base
    cfg.osmdroidTileCache = File(base, "tiles")
    cfg.tileFileSystemCacheMaxBytes = 80L * 1024 * 1024
    cfg.tileFileSystemCacheTrimBytes = 60L * 1024 * 1024
    osmConfigured = true
}

/**
 * Stage tint: tiles are mostly desaturated, then pulled toward lavender (#F3F1EC), so the real map reads like the board's
 * lavender city (white roads stay white, blocks and water turn lilac-grey) and sits quietly behind the sheet.
 */
private fun softTileFilter(): ColorMatrixColorFilter {
    val m = ColorMatrix().apply { setSaturation(0.3f) }
    // out = 0.74 * in + 0.26 * lavender (235, 227, 254)
    m.postConcat(ColorMatrix(floatArrayOf(0.74f, 0f, 0f, 0f, 61f, 0f, 0.74f, 0f, 0f, 59f, 0f, 0f, 0.74f, 0f, 66f, 0f, 0f, 0f, 1f, 0f)))
    return ColorMatrixColorFilter(m)
}

private fun markerDrawable(context: Context, kind: OsmMarkerKind): Drawable {
    val d = context.resources.displayMetrics.density
    val size = (36 * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG); val r = size / 2f
    fun disc(radius: Float, color: Int) { p.color = color; c.drawCircle(r, r, radius, p) }
    // stage markers: origin = white dot with a deep ring, destination = deep pin with a lime centre, you = electric dot in a
    // white ring (its pulse is [PulseOverlay]), driver = the top-view car in lime (board `#car-top-lime`)
    when (kind) {
        OsmMarkerKind.PICKUP -> { disc(r * 0.62f, 0x33111416); disc(r * 0.52f, 0xFF111416.toInt()); disc(r * 0.30f, 0xFFFFFFFF.toInt()) }
        OsmMarkerKind.DROPOFF -> { disc(r * 0.80f, 0x40111416); disc(r * 0.72f, 0xFF111416.toInt()); disc(r * 0.28f, 0xFFE4572E.toInt()) }
        OsmMarkerKind.USER -> { disc(r * 0.70f, 0x55111416); disc(r * 0.62f, 0xFFFFFFFF.toInt()); disc(r * 0.42f, 0xFF111416.toInt()) }
        OsmMarkerKind.DRIVER -> {
            val k = size / 40f
            fun rr(x: Float, y: Float, w: Float, h: Float, rad: Float, color: Int) { p.color = color; c.drawRoundRect(android.graphics.RectF((x + 9f) * k, (y + 2f) * k, (x + 9f + w) * k, (y + 2f + h) * k), rad * k, rad * k, p) }
            rr(2f, 2.5f, 18f, 34f, 8f, 0x40111416)
            rr(2f, 1f, 18f, 34f, 8f, 0xFFE4572E.toInt())
            rr(5f, 8f, 12f, 7f, 3f, 0xFF111416.toInt())
            rr(5f, 24f, 12f, 5f, 2.5f, 0xB3111416.toInt())
        }
    }
    return BitmapDrawable(context.resources, bmp)
}

/**
 * "You are here" pulse (stage motion 7): a ring grows 0 → 22 dp around the user dot while fading 0.35 → 0, every 2.4 s.
 * Drawn under the markers; still (a faint fixed ring) with Reduce Motion.
 */
private class PulseOverlay(private val mapView: MapView, var point: GeoPoint, private val animate: Boolean) : org.osmdroid.views.overlay.Overlay() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111416.toInt() }
    override fun draw(c: Canvas, projection: org.osmdroid.views.Projection) {
        val pt = projection.toPixels(point, null)
        val d = mapView.resources.displayMetrics.density
        val t = if (animate) (android.os.SystemClock.uptimeMillis() % 2400L) / 2400f else 0.3f
        paint.alpha = ((1f - t) * 0.35f * 255).toInt()
        c.drawCircle(pt.x.toFloat(), pt.y.toFloat(), (11f + 22f * t) * d, paint)
        if (animate) mapView.postInvalidateDelayed(40)
    }
}

/**
 * The map itself. [markers] are drawn as small round pins; with two or more the camera fits them all, with one it centres on it,
 * with none it shows [center]. [onCenterSettled] reports the map centre shortly after the user stops moving it (for a pin picker).
 */
@Composable
fun OsmMapView(
    modifier: Modifier = Modifier,
    center: GeoPoint = GeoPoint(36.7538, 3.0588),
    zoom: Double = 13.0,
    markers: List<OsmMarker> = emptyList(),
    interactive: Boolean = true,
    attributionPadding: PaddingValues = PaddingValues(8.dp),
    onCenterSettled: ((latitude: Double, longitude: Double) -> Unit)? = null
) {
    val context = LocalContext.current
    remember { configureOsm(context) }
    val mapView = remember {
        MapView(context).apply {
            setTileSource(TILE_SOURCE)
            setMultiTouchControls(interactive)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 3.0; maxZoomLevel = 19.0
            isTilesScaledToDpi = true
            overlayManager.tilesOverlay.setColorFilter(softTileFilter())
            controller.setZoom(zoom); controller.setCenter(center)
        }
    }
    val animatePulse = !dz.kherja.app.ui.glass.motion.LocalReduceMotion.current
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) { Lifecycle.Event.ON_RESUME -> mapView.onResume(); Lifecycle.Event.ON_PAUSE -> mapView.onPause(); else -> Unit }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); mapView.onPause(); mapView.onDetach() }
    }
    if (onCenterSettled != null) {
        DisposableEffect(mapView) {
            val handler = Handler(Looper.getMainLooper())
            val report = Runnable { val c = mapView.mapCenter; onCenterSettled(c.latitude, c.longitude) }
            val listener = object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean { handler.removeCallbacks(report); handler.postDelayed(report, 450); return false }
                override fun onZoom(event: ZoomEvent?): Boolean { handler.removeCallbacks(report); handler.postDelayed(report, 450); return false }
            }
            mapView.addMapListener(listener)
            handler.postDelayed(report, 600)
            onDispose { handler.removeCallbacks(report); mapView.removeMapListener(listener) }
        }
    }
    // Camera: fit all markers once their set changes (not on every driver movement).
    val fitKey = markers.filter { it.kind != OsmMarkerKind.DRIVER }.map { it.id to (it.latitude to it.longitude) }
    LaunchedEffect(fitKey, center) {
        val pts = markers.filter { it.kind != OsmMarkerKind.DRIVER }.map { GeoPoint(it.latitude, it.longitude) }
        mapView.post {
            when {
                pts.size >= 2 -> runCatching { mapView.zoomToBoundingBox(BoundingBox.fromGeoPoints(pts), false, (80 * context.resources.displayMetrics.density).toInt()) }
                pts.size == 1 -> { mapView.controller.setZoom(15.0); mapView.controller.setCenter(pts[0]) }
                else -> { mapView.controller.setZoom(zoom); mapView.controller.setCenter(center) }
            }
        }
    }
    Box(modifier) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.matchParentSize(),
            update = { v ->
                v.overlays.removeAll { it is Marker || it is PulseOverlay }
                markers.firstOrNull { it.kind == OsmMarkerKind.USER }?.let { u -> v.overlays.add(PulseOverlay(v, GeoPoint(u.latitude, u.longitude), animatePulse)) }
                markers.forEach { m ->
                    v.overlays.add(Marker(v).apply {
                        position = GeoPoint(m.latitude, m.longitude)
                        icon = markerDrawable(context, m.kind)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                        setInfoWindow(null)
                        relatedObject = m.id
                    })
                }
                v.invalidate()
            }
        )
        Text(
            "© OpenStreetMap",
            modifier = Modifier.align(Alignment.BottomStart).padding(attributionPadding)
                .clip(RoundedCornerShape(6.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
            style = TextStyle(fontSize = 10.sp, color = Color(0xFF5F646A))
        )
    }
}
