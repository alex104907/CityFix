package com.example.cityfix

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color as AndroidColor
import android.graphics.drawable.BitmapDrawable
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.cityfix.data.ReportEntity
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import android.util.Log
import android.graphics.drawable.GradientDrawable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import kotlin.math.round

@Composable
fun MapScreen(
    reports: List<ReportEntity>,
    onReportClick: (ReportEntity) -> Unit
) {
    val context = LocalContext.current

    var mapView by remember { mutableStateOf<MapView?>(null) }
    var myLocationOverlay by remember {
        mutableStateOf<MyLocationNewOverlay?>(null)
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var locationMessage by remember { mutableStateOf<String?>(null) }
    var selectedReportsGroup by remember {
        mutableStateOf<List<ReportEntity>?>(null)
    }

    val locationPermissionLauncher =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { permissions ->
            hasLocationPermission =
                permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        permissions[Manifest.permission.ACCESS_COARSE_LOCATION] == true

            if (!hasLocationPermission) {
                locationMessage = "Разрешение на геолокацию не предоставлено"
            }
        }

    val map = remember {
        Configuration.getInstance().userAgentValue =
            "CityFix/1.0 (ru.cityfix.mobile)"

        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setBuiltInZoomControls(true)
            controller.setZoom(12.0)
            controller.setCenter(GeoPoint(55.0084, 82.9357))
            overlays.add(CopyrightOverlay(context))
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            val locationOverlay = MyLocationNewOverlay(
                GpsMyLocationProvider(context),
                map
            )

            locationOverlay.enableMyLocation()
            map.overlays.add(locationOverlay)
            myLocationOverlay = locationOverlay
            map.invalidate()
        }
    }

    AndroidView(
        factory = {
            mapView = map
            map
        },
        modifier = Modifier.fillMaxSize(),
        update = { currentMap ->
            currentMap.overlays.removeAll { it is Marker }

            val reportsWithCoordinates = reports.filter {
                it.latitude != null && it.longitude != null
            }

// Группируем обращения, координаты которых совпадают
            val groupedReports = reportsWithCoordinates.groupBy {
                Pair(
                    round(it.latitude!! * 100000) / 100000,
                    round(it.longitude!! * 100000) / 100000
                )
            }

            groupedReports.forEach { (_, group) ->

                val firstReport = group.first()

                val marker = Marker(currentMap).apply {
                    position = GeoPoint(
                        firstReport.latitude!!,
                        firstReport.longitude!!
                    )

                    title = if (group.size == 1) {
                        firstReport.title
                    } else {
                        "Обращений: ${group.size}"
                    }

                    icon = createStatusMarker(
                        context,
                        firstReport.status
                    )

                    setAnchor(
                        Marker.ANCHOR_CENTER,
                        Marker.ANCHOR_CENTER
                    )

                    setOnMarkerClickListener { _, _ ->
                        selectedReportsGroup = group
                        true
                    }
                }

                currentMap.overlays.add(marker)
            }

            currentMap.invalidate()
        }

    )

    Box(modifier = Modifier.fillMaxSize()) {

        Column(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(12.dp)
                .background(
                    Color.White.copy(alpha = 0.95f),
                    RoundedCornerShape(12.dp)
                )
                .padding(12.dp)
        ) {
            Text(
                text = "Обращения на карте",
                style = MaterialTheme.typography.titleMedium
            )

            Text(
                text = "Всего: ${reports.size}",
                style = MaterialTheme.typography.bodySmall
            )

            Text(
                text = "С координатами: ${
                    reports.count {
                        it.latitude != null && it.longitude != null
                    }
                }",
                style = MaterialTheme.typography.bodySmall
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(12.dp)
                .background(
                    Color.White.copy(alpha = 0.95f),
                    RoundedCornerShape(12.dp)
                )
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                "Статусы",
                style = MaterialTheme.typography.labelLarge
            )

            LegendItem("Новое", Color(0xFF2563EB))
            LegendItem("На проверке", Color(0xFFEA8B21))
            LegendItem("В работе", Color(0xFFEA8B21))
            LegendItem("Решено", Color(0xFF16A36A))
            LegendItem("Отклонено", Color(0xFFDC5555))
        }

        FloatingActionButton(
            onClick = {
                if (!hasLocationPermission) {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                } else {
                    val fusedClient =
                        LocationServices.getFusedLocationProviderClient(context)

                    try {
                        fusedClient.getCurrentLocation(
                            Priority.PRIORITY_HIGH_ACCURACY,
                            CancellationTokenSource().token
                        ).addOnSuccessListener { location ->
                            if (location != null) {
                                map.controller.animateTo(
                                    GeoPoint(
                                        location.latitude,
                                        location.longitude
                                    )
                                )
                                map.controller.setZoom(17.0)
                                locationMessage = null
                            } else {
                                locationMessage =
                                    "Не удалось получить местоположение"
                            }
                        }.addOnFailureListener {
                            locationMessage =
                                "Ошибка получения местоположения"
                        }
                    } catch (e: SecurityException) {
                        locationMessage =
                            "Нет разрешения на геолокацию"
                    }
                }
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = "Моё местоположение"
            )
        }

        locationMessage?.let { message ->
            Snackbar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 90.dp)
            ) {
                Text(message)
            }
        }
    }

    DisposableEffect(map) {
        map.onResume()

        onDispose {
            myLocationOverlay?.disableMyLocation()
            map.onPause()
            map.onDetach()
        }
    }
    selectedReportsGroup?.let { group ->

        AlertDialog(
            onDismissRequest = {
                selectedReportsGroup = null
            },

            title = {
                Text("Обращения в этой точке")
            },

            text = {
                Column {
                    group.forEach { report ->

                        TextButton(
                            onClick = {
                                selectedReportsGroup = null
                                onReportClick(report)
                            }
                        ) {
                            Column {
                                Text(report.title)
                                Text(
                                    text = "${report.category} • ${report.status}",
                                    color = androidx.compose.ui.graphics.Color.Gray
                                )
                            }
                        }
                    }
                }
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        selectedReportsGroup = null
                    }
                ) {
                    Text("Закрыть")
                }
            }
        )
    }
}

@Composable
private fun LegendItem(
    title: String,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )

        Text(
            text = title,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

private fun getStatusColor(status: String): Int {
    return when (status) {
        "Новое" -> AndroidColor.rgb(37, 99, 235)
        "На проверке" -> AndroidColor.rgb(234, 139, 33)
        "Передано исполнителю" -> AndroidColor.rgb(139, 92, 246)
        "В работе" -> AndroidColor.rgb(234, 139, 33)
        "Решено" -> AndroidColor.rgb(22, 163, 106)
        "Отклонено" -> AndroidColor.rgb(220, 85, 85)
        else -> AndroidColor.GRAY
    }
}

private fun createMarkerIcon(
    context: Context,
    color: Int
): BitmapDrawable {
    val size = 48

    val bitmap = Bitmap.createBitmap(
        size,
        size,
        Bitmap.Config.ARGB_8888
    )

    val canvas = Canvas(bitmap)

    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        style = Paint.Style.FILL
    }

    canvas.drawCircle(
        size / 2f,
        size / 2f,
        17f,
        paint
    )

    paint.color = AndroidColor.WHITE

    canvas.drawCircle(
        size / 2f,
        size / 2f,
        7f,
        paint
    )

    return BitmapDrawable(context.resources, bitmap)
}
private fun createStatusMarker(context: Context, status: String): GradientDrawable {
    val color = when (status) {
        "Новое" -> android.graphics.Color.rgb(37, 99, 235)
        "На проверке", "В работе" -> android.graphics.Color.rgb(234, 139, 33)
        "Передано исполнителю" -> android.graphics.Color.rgb(147, 51, 234)
        "Решено" -> android.graphics.Color.rgb(22, 163, 106)
        "Отклонено" -> android.graphics.Color.rgb(220, 85, 85)
        else -> android.graphics.Color.GRAY
    }

    val size = (24 * context.resources.displayMetrics.density).toInt()

    return GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
        setStroke(
            (2 * context.resources.displayMetrics.density).toInt(),
            android.graphics.Color.WHITE
        )
        setSize(size, size)
    }
}


/**
 * Полноэкранный выбор точки на карте.
 * Пользователь перемещает карту, а координаты берутся из её центра.
 */
@Composable
fun LocationPickerDialog(
    initialLatitude: Double?,
    initialLongitude: Double?,
    onDismiss: () -> Unit,
    onConfirm: (Double, Double) -> Unit
) {
    val context = LocalContext.current

    val startPoint = remember(initialLatitude, initialLongitude) {
        GeoPoint(
            initialLatitude ?: 55.0084,
            initialLongitude ?: 82.9357
        )
    }

    val pickerMap = remember {
        Configuration.getInstance().userAgentValue =
            "CityFix/1.0 (ru.cityfix.mobile)"

        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            setBuiltInZoomControls(true)
            controller.setZoom(if (initialLatitude != null) 17.0 else 12.0)
            controller.setCenter(startPoint)
            overlays.add(CopyrightOverlay(context))
        }
    }

    DisposableEffect(pickerMap) {
        pickerMap.onResume()
        onDispose {
            pickerMap.onPause()
            pickerMap.onDetach()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ComposeColor.White,
            shape = RoundedCornerShape(0.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { pickerMap },
                    modifier = Modifier.fillMaxSize()
                )

                // Этот маркер остаётся в центре, пока пользователь двигает карту.
                Text(
                    text = "📍",
                    fontSize = 38.sp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .offset(y = (-19).dp)
                )

                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    color = ComposeColor.White.copy(alpha = 0.96f),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text("Отмена")
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Указать место на карте",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth(),
                    color = ComposeColor.White.copy(alpha = 0.97f),
                    shadowElevation = 8.dp
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Перемести карту так, чтобы нужное место оказалось под маркером.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                val center = pickerMap.mapCenter
                                onConfirm(center.latitude, center.longitude)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("Подтвердить место")
                        }
                    }
                }
            }
        }
    }
}
