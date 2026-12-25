package com.skycast.weather

import android.Manifest
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.LocationManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToInt

private val Ink = Color(0xFF071426)
private val Panel = Color(0xFF11243B)
private val Muted = Color(0xFF9DB0C7)
private val Cyan = Color(0xFF71D9E8)
private val White = Color(0xFFF4F8FC)
private object AppContextHolder { lateinit var context: android.content.Context }

private data class Hour(val time: String, val temp: Double, val code: Int, val rain: Int)
private data class HistoricalPoint(val time: String, val temp: Double)
private data class Day(val date: String, val high: Double, val low: Double, val code: Int, val rain: Int)
private data class Snapshot(
    val temp: Double, val feels: Double, val code: Int, val humidity: Int,
    val wind: Double, val pressure: Double, val uv: Double, val rain: Int,
    val hours: List<Hour>, val days: List<Day>, val history: List<HistoricalPoint>
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7, 20, 38)
        window.navigationBarColor = android.graphics.Color.rgb(7, 20, 38)
        AppContextHolder.context = applicationContext
        setContent { SkyCastApp() }
    }
}

@Composable
private fun SkyCastApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<Snapshot?>(null) }
    var city by remember { mutableStateOf("Oran, Algeria") }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var fahrenheit by remember { mutableStateOf(false) }

    fun loadWeather(lat: Double, lon: Double, label: String) {
        scope.launch {
            loading = true
            error = null
            try {
                data = withContext(Dispatchers.IO) { requestWeather(lat, lon) }
                city = label
            } catch (_: Exception) {
                error = "Unable to load weather. Check your connection and try again."
            } finally { loading = false }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true || grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true) {
            scope.launch {
                try {
                    val client = LocationServices.getFusedLocationProviderClient(context)
                    val loc = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token).await()
                        ?: client.lastLocation.await()
                    if (loc != null) {
                        val label = withContext(Dispatchers.IO) { locationLabel(loc.latitude, loc.longitude) }
                        loadWeather(loc.latitude, loc.longitude, label)
                    } else error = "Location unavailable. Turn on device location and try again."
                } catch (_: Exception) { error = "Unable to get your location." }
            }
        }
    }

    fun locate() {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) {
            val manager = context.getSystemService(android.content.Context.LOCATION_SERVICE) as LocationManager
            if (!manager.isProviderEnabled(LocationManager.GPS_PROVIDER) && !manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                error = "Device location is turned off. Enable Location in Android settings."
                return
            }
            scope.launch {
                try {
                    val client = LocationServices.getFusedLocationProviderClient(context)
                    val loc = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, CancellationTokenSource().token).await()
                        ?: client.lastLocation.await()
                    if (loc != null) {
                        val label = withContext(Dispatchers.IO) { locationLabel(loc.latitude, loc.longitude) }
                        loadWeather(loc.latitude, loc.longitude, label)
                    } else error = "Location unavailable. Turn on device location and try again."
                } catch (_: Exception) { error = "Unable to get your location." }
            }
        } else permissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    fun searchCity() {
        val query = search.trim()
        if (query.isEmpty()) return
        scope.launch {
            loading = true
            error = null
            try {
                val point = withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    Geocoder(context, Locale.getDefault()).getFromLocationName(query, 1)?.firstOrNull()
                }
                if (point == null) error = "City not found. Try another spelling."
                else loadWeather(point.latitude, point.longitude, point.locality ?: query)
            } catch (_: Exception) { error = "City search failed. Check your connection." }
            finally { loading = false }
        }
    }

    LaunchedEffect(Unit) { loadWeather(35.6971, -0.6308, "Oran, Algeria") }

    MaterialTheme(colorScheme = darkColorScheme(primary = Cyan, background = Ink, surface = Panel, onBackground = White, onSurface = White)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(Ink),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("SKYCAST", color = Cyan, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                        Text("Weather, clearly.", color = Muted, fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (fahrenheit) "°F" else "°C", color = White, fontWeight = FontWeight.SemiBold)
                        Switch(checked = fahrenheit, onCheckedChange = { fahrenheit = it })
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = search, onValueChange = { search = it }, modifier = Modifier.weight(1f),
                        singleLine = true, placeholder = { Text("Search city", color = Muted) },
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = White, unfocusedTextColor = White,
                            focusedBorderColor = Cyan, unfocusedBorderColor = Panel, cursorColor = Cyan
                        )
                    )
                    Button(onClick = { searchCity() }, colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink), shape = RoundedCornerShape(14.dp)) {
                        Text("Go", fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { locate() }) { Text("◎", color = Cyan, fontSize = 25.sp) }
                }
            }
            if (loading && data == null) item { LoadingPanel() }
            if (error != null) item {
                Text(error ?: "", color = Color(0xFFFFB4A9), modifier = Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(14.dp)).padding(16.dp))
            }
            data?.let { w ->
                item {
                    Column(
                        Modifier.fillMaxWidth().background(
                            Brush.linearGradient(listOf(Color(0xFF183D59), Color(0xFF10243B), Color(0xFF182B48))),
                            RoundedCornerShape(28.dp)
                        ).padding(24.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("⌖  " + city, color = White, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.weight(1f))
                            Text("LIVE", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(weatherLabel(w.code), color = White, fontSize = 19.sp, fontWeight = FontWeight.Medium)
                                Text(tempText(w.temp, fahrenheit), color = White, fontSize = 76.sp, fontWeight = FontWeight.Light, letterSpacing = (-4).sp)
                                Text("Feels like " + tempText(w.feels, fahrenheit), color = Muted, fontSize = 14.sp)
                            }
                            Text(weatherEmoji(w.code), fontSize = 76.sp)
                        }
                        Spacer(Modifier.height(18.dp))
                        HorizontalDivider(color = Color.White.copy(alpha = .13f))
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MiniStat("HUMIDITY", w.humidity.toString() + "%")
                            MiniStat("WIND", w.wind.roundToInt().toString() + " km/h")
                            MiniStat("RAIN CHANCE", w.rain.toString() + "%")
                        }
                    }
                }
                item { SectionTitle("Temperature history", "Previous 48 hours · hourly") }
                item { TemperatureHistoryChart(w.history, fahrenheit) }
                item { SectionTitle("Hourly forecast", "Next 24 hours") }
                item {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        w.hours.forEach { hour ->
                            Column(
                                Modifier.width(76.dp).background(Panel, RoundedCornerShape(18.dp)).padding(vertical = 14.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(hour.time, color = Muted, fontSize = 11.sp)
                                Spacer(Modifier.height(10.dp))
                                Text(weatherEmoji(hour.code), fontSize = 25.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(tempText(hour.temp, fahrenheit), color = White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                Text(hour.rain.toString() + "%", color = Cyan, fontSize = 11.sp)
                            }
                        }
                    }
                }
                item { SectionTitle("7-day forecast", "Daily outlook") }
                items(w.days) { day ->
                    Row(
                        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(16.dp)).padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(day.date, color = White, modifier = Modifier.weight(1.15f), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                        Text(weatherEmoji(day.code), fontSize = 22.sp)
                        Text(day.rain.toString() + "%", color = Cyan, fontSize = 11.sp, modifier = Modifier.width(42.dp))
                        Text(tempText(day.low, fahrenheit), color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.width(12.dp))
                        Text(tempText(day.high, fahrenheit), color = White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                item { SectionTitle("Weather details", "Atmospheric conditions") }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DetailCard("Humidity", w.humidity.toString() + "%", "Relative moisture", Modifier.weight(1f))
                            DetailCard("Wind speed", w.wind.roundToInt().toString() + " km/h", "10 m above ground", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DetailCard("Pressure", w.pressure.roundToInt().toString() + " hPa", "Surface pressure", Modifier.weight(1f))
                            DetailCard("UV index", String.format(Locale.US, "%.1f", w.uv), uvLabel(w.uv), Modifier.weight(1f))
                        }
                    }
                }
                item { Text("Weather data: Open-Meteo", color = Muted, fontSize = 11.sp, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
            }
            if (loading && data != null) item { Text("Updating forecast…", color = Cyan, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun LoadingPanel() {
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(22.dp)).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = Cyan)
        Spacer(Modifier.height(12.dp))
        Text("Loading forecast…", color = Muted)
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, color = White, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(label, color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
        Spacer(Modifier.height(5.dp))
        Text(value, color = White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun DetailCard(title: String, value: String, hint: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Panel, RoundedCornerShape(18.dp)).padding(15.dp)) {
        Text(title, color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(9.dp))
        Text(value, color = White, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(3.dp))
        Text(hint, color = Muted, fontSize = 10.sp)
    }
}

private fun requestWeather(lat: Double, lon: Double): Snapshot {
    val query = "latitude=" + lat + "&longitude=" + lon +
        "&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,surface_pressure,wind_speed_10m" +
        "&hourly=temperature_2m,precipitation_probability,weather_code,uv_index" +
        "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
        "&past_days=2&forecast_days=7&timezone=auto"
    val connection = (URL("https://api.open-meteo.com/v1/forecast?" + query).openConnection() as HttpURLConnection).apply {
        connectTimeout = 12000
        readTimeout = 12000
        requestMethod = "GET"
    }
    try {
        val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val current = json.getJSONObject("current")
        val hourly = json.getJSONObject("hourly")
        val daily = json.getJSONObject("daily")
        val now = current.getString("time")
        val times = hourly.getJSONArray("time")
        var start = 0
        for (i in 0 until times.length()) {
            if (times.getString(i) >= now) { start = i; break }
        }
        val hours = (start until minOf(start + 24, times.length())).map { i ->
            Hour(
                hourLabel(times.getString(i)),
                hourly.getJSONArray("temperature_2m").getDouble(i),
                hourly.getJSONArray("weather_code").getInt(i),
                hourly.getJSONArray("precipitation_probability").optInt(i, 0)
            )
        }
        val history = (0 until start).map { i ->
            HistoricalPoint(hourLabel(times.getString(i)), hourly.getJSONArray("temperature_2m").getDouble(i))
        }.takeLast(48)
        val dates = daily.getJSONArray("time")
        val days = (0 until dates.length()).map { i ->
            Day(
                if (i == 0) "Today" else dayLabel(dates.getString(i)),
                daily.getJSONArray("temperature_2m_max").getDouble(i),
                daily.getJSONArray("temperature_2m_min").getDouble(i),
                daily.getJSONArray("weather_code").getInt(i),
                daily.getJSONArray("precipitation_probability_max").optInt(i, 0)
            )
        }
        return Snapshot(
            current.getDouble("temperature_2m"),
            current.getDouble("apparent_temperature"),
            current.getInt("weather_code"),
            current.getInt("relative_humidity_2m"),
            current.getDouble("wind_speed_10m"),
            current.getDouble("surface_pressure"),
            hourly.getJSONArray("uv_index").optDouble(start, 0.0),
            hourly.getJSONArray("precipitation_probability").optInt(start, 0),
            hours, days, history
        )
    } finally { connection.disconnect() }
}


@Composable
private fun TemperatureHistoryChart(points: List<HistoricalPoint>, fahrenheit: Boolean) {
    if (points.isEmpty()) {
        Text("Historical temperature data is unavailable yet.", color = Muted, fontSize = 12.sp)
        return
    }
    val values = points.map { if (fahrenheit) it.temp * 9 / 5 + 32 else it.temp }
    val minValue = (values.minOrNull() ?: 0.0) - 1.5
    val maxValue = (values.maxOrNull() ?: 1.0) + 1.5
    Column(Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(20.dp)).padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("${values.minOrNull()?.roundToInt()}° low", color = Muted, fontSize = 11.sp)
            Text("${values.maxOrNull()?.roundToInt()}° high", color = Cyan, fontSize = 11.sp)
        }
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().height(170.dp)) {
            val left = 12f
            val right = size.width - 12f
            val top = 12f
            val bottom = size.height - 12f
            val chartHeight = bottom - top
            val chartWidth = right - left
            for (i in 0..3) {
                val y = top + chartHeight * i / 3f
                drawLine(Color.White.copy(alpha = 0.10f), Offset(left, y), Offset(right, y), 1f)
            }
            val path = Path()
            values.forEachIndexed { index, value ->
                val x = left + chartWidth * index / (values.size - 1).coerceAtLeast(1)
                val y = bottom - ((value - minValue) / (maxValue - minValue).coerceAtLeast(1.0)).toFloat() * chartHeight
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Cyan, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            val lastX = left + chartWidth
            val lastY = bottom - ((values.last() - minValue) / (maxValue - minValue).coerceAtLeast(1.0)).toFloat() * chartHeight
            drawCircle(Color(0xFFFFC857), radius = 5.dp.toPx(), center = Offset(lastX, lastY))
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("48h ago", color = Muted, fontSize = 10.sp)
            Text("24h ago", color = Muted, fontSize = 10.sp)
            Text("Now", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun locationLabel(latitude: Double, longitude: Double): String {
    return try {
        @Suppress("DEPRECATION")
        val address = Geocoder(AppContextHolder.context, Locale.getDefault())
            .getFromLocation(latitude, longitude, 1)?.firstOrNull()
        val place = address?.locality ?: address?.subAdminArea ?: address?.adminArea
        if (place.isNullOrBlank()) "Current location" else {
            val country = address?.countryName
            if (country.isNullOrBlank()) place else "$place, $country"
        }
    } catch (_: Exception) { "Current location" }
}

private fun tempText(celsius: Double, fahrenheit: Boolean): String {
    val value = if (fahrenheit) celsius * 9 / 5 + 32 else celsius
    return value.roundToInt().toString() + "°"
}

private fun hourLabel(value: String): String = try {
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).parse(value)?.let {
        SimpleDateFormat("ha", Locale.getDefault()).format(it).lowercase()
    } ?: value.takeLast(5)
} catch (_: Exception) { value.takeLast(5) }

private fun dayLabel(value: String): String = try {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(value)?.let {
        SimpleDateFormat("EEE", Locale.getDefault()).format(it)
    } ?: value
} catch (_: Exception) { value }

private fun weatherLabel(code: Int): String = when (code) {
    0 -> "Clear sky"
    1, 2 -> "Mostly clear"
    3 -> "Cloudy"
    45, 48 -> "Fog"
    in 51..57 -> "Drizzle"
    in 61..67 -> "Rain"
    in 71..77 -> "Snow"
    in 80..82 -> "Rain showers"
    in 85..86 -> "Snow showers"
    in 95..99 -> "Thunderstorm"
    else -> "Current conditions"
}

private fun weatherEmoji(code: Int): String = when (code) {
    0 -> "☀️"
    1, 2 -> "🌤️"
    3 -> "☁️"
    45, 48 -> "🌫️"
    in 51..57 -> "🌦️"
    in 61..67 -> "🌧️"
    in 71..77 -> "❄️"
    in 80..82 -> "🌦️"
    in 85..86 -> "🌨️"
    in 95..99 -> "⛈️"
    else -> "🌡️"
}

private fun uvLabel(value: Double): String = when {
    value < 3 -> "Low exposure"
    value < 6 -> "Moderate exposure"
    value < 8 -> "High exposure"
    value < 11 -> "Very high exposure"
    else -> "Extreme exposure"
}
