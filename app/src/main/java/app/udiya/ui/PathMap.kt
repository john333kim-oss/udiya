package app.udiya.ui

import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.graphics.Outline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.udiya.core.Fix
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * OpenStreetMap(키 필요 없음)에 하루 경로를 그린다. 5분마다의 점, 이은 선, 첫 점(초록)과 마지막 위치(핀).
 * 참고: OSM 기본 타일 서버는 개인·소량 사용만 허용한다.
 */
@Composable
fun PathMap(points: List<Fix>, lineColor: Color, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val density = ctx.resources.displayMetrics.density
    val mapView = remember {
        Configuration.getInstance().apply {
            userAgentValue = ctx.packageName
            osmdroidBasePath = File(ctx.cacheDir, "osmdroid")
            osmdroidTileCache = File(ctx.cacheDir, "osmdroid/tiles")
        }
        MapView(ctx).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.SHOW_AND_FADEOUT)
            isTilesScaledToDpi = true
            controller.setZoom(12.0)
            controller.setCenter(GeoPoint(37.5665, 126.9780))   // 기록이 없을 때는 서울
            // 지도 타일이 카드 밖(위쪽 글자)으로 그려지지 않게 둥근 카드 모양으로 자른다
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, CARD_RADIUS_DP * density)
                }
            }
            clipToOutline = true
        }
    }
    val drawnKey = remember { arrayOfNulls<String>(1) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            mapView.onDetach()
        }
    }
    val shape = RoundedCornerShape(CARD_RADIUS_DP.dp)
    Box(modifier.clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)) {
    AndroidView(
        factory = { mapView },
        modifier = Modifier.matchParentSize(),
        update = { map ->
            val key = "${points.size}:${points.firstOrNull()?.ts}:${points.lastOrNull()?.ts}"
            if (key != drawnKey[0]) {
                drawnKey[0] = key
                map.overlays.clear()
                if (points.isNotEmpty()) {
                    val geo = points.map { GeoPoint(it.lat, it.lon) }
                    map.overlays.add(Polyline(map).apply {
                        setPoints(geo)
                        outlinePaint.color = lineColor.toArgb()
                        outlinePaint.strokeWidth = 4f * density
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                    })
                    val fmt = SimpleDateFormat("HH:mm", Locale.KOREA)
                    points.forEachIndexed { i, f ->
                        if (i == points.lastIndex) return@forEachIndexed
                        val first = i == 0
                        map.overlays.add(Marker(map).apply {
                            position = GeoPoint(f.lat, f.lon)
                            icon = dot(if (first) 0xFF2EB872.toInt() else lineColor.toArgb(), if (first) 14f else 8f, density)
                            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                            title = (if (first) "첫 기록 " else "") + fmt.format(Date(f.ts))
                        })
                    }
                    val last = points.last()
                    map.overlays.add(Marker(map).apply {
                        position = GeoPoint(last.lat, last.lon)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = "마지막 위치 " + fmt.format(Date(last.ts))
                    })
                    if (geo.size < 2) {
                        map.controller.setZoom(16.0)
                        map.controller.setCenter(geo.last())
                    } else {
                        val box = BoundingBox.fromGeoPoints(geo).increaseByScale(1.3f)
                        map.post {
                            map.zoomToBoundingBox(box, false)
                            if (map.zoomLevelDouble > 17.0) map.controller.setZoom(17.0)
                        }
                    }
                }
                map.invalidate()
            }
        },
    )
    }
}

private const val CARD_RADIUS_DP = 16f

private fun dot(color: Int, sizeDp: Float, density: Float) = GradientDrawable().apply {
    shape = GradientDrawable.OVAL
    setColor(color)
    setStroke((1.5f * density).toInt(), 0xFFFFFFFF.toInt())
    val px = (sizeDp * density).toInt()
    setSize(px, px)
}
