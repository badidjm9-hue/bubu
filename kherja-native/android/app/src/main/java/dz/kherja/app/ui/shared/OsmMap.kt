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

/** Soft, slightly desaturated and lightened tiles, so the map sits quietly behind the glass UI. */
private fun softTileFilter(): ColorMatrixColorFilter {
    val m = ColorMatrix().apply { setSaturation(0.55f) }
    m.postConcat(ColorMatrix(floatArrayOf(0.92f, 0f, 0f, 0f, 22f, 0f, 0.92f, 0f, 0f, 22f, 0f, 0f, 0.95f, 0f, 28f, 0f, 0f, 0f, 1f, 0f)))
    return ColorMatrixColorFilter(m)
}

private fun markerDrawable(context: Context, kind: OsmMarkerKind): Drawable {
    val d = context.resources.displayMetrics.density
    val size = (36 * d).toInt()
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp); val p = Paint(Paint.ANTI_ALIAS_FLAG); val r = size / 2f
    fun disc(radius: Float, color: Int) { p.color = color; c.drawCircle(r, r, radius, p) }
    when (kind) {
        OsmMarkerKind.PICKUP -> { disc(r * 0.86f, 0x40000000); disc(r * 0.78f, 0xFFFFFFFF.toInt()); disc(r * 0.58f, 0xFF5126D8.toInt()) }
        OsmMarkerKind.DROPOFF -> { disc(r * 0.86f, 0x40000000); disc(r * 0.78f, 0xFFFFFFFF.toInt()); disc(r * 0.62f, 0xFF17132B.toInt()); disc(r * 0.26f, 0xFFC8F560.toInt()) }
        OsmMarkerKind.DRIVER -> { disc(r * 0.86f, 0x40000000); disc(r * 0.78f, 0xFFFFFFFF.toInt()); disc(r * 0.62f, 0xFF6A3FE6.toInt()); disc(r * 0.22f, 0xFFFFFFFF.toInt()) }
        OsmMarkerKind.USER -> { disc(r * 0.95f, 0x331A73E8); disc(r * 0.46f, 0xFFFFFFFF.toInt()); disc(r * 0.36f, 0xFF1A73E8.toInt()) }
    }
    return BitmapDrawable(context.resources, bmp)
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
                v.overlays.removeAll { it is Marker }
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
            style = TextStyle(fontSize = 10.sp, color = Color(0xFF5E5875))
        )
    }
}
