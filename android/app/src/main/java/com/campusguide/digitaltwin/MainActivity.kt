package com.campusguide.digitaltwin

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import org.maplibre.android.MapLibre
import org.maplibre.android.annotations.Marker
import org.maplibre.android.annotations.MarkerOptions
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.FillExtrusionLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionColor
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionHeight
import org.maplibre.android.style.layers.PropertyFactory.fillExtrusionOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

private data class CampusPlace(
    val name: String,
    val category: String,
    val ring: List<LatLng>,
    val center: LatLng,
    val isFlat: Boolean
)

class MainActivity : Activity(), LocationListener, TextToSpeech.OnInitListener {
    private lateinit var mapView: MapView
    private lateinit var searchField: EditText
    private lateinit var destinationLabel: TextView
    private lateinit var distanceLabel: TextView
    private lateinit var timeLabel: TextView
    private lateinit var instructionLabel: TextView
    private lateinit var startButton: Button
    private lateinit var errorLabel: TextView
    private lateinit var resultList: LinearLayout
    private lateinit var resultsScroll: ScrollView
    private lateinit var categoryRow: LinearLayout
    private lateinit var languageButton: TextView
    private lateinit var modeButton: TextView
    private lateinit var basemapButton: TextView
    private lateinit var voiceButton: TextView
    private lateinit var map: MapLibreMap
    private lateinit var locationManager: LocationManager
    private var tts: TextToSpeech? = null
    private var userMarker: Marker? = null
    private var selectedPlace: CampusPlace? = null
    private var currentLocation: Location? = null
    private var routeInProgress = false
    private var isNavigating = false
    private var isSatellite = true
    private var is3d = true
    private var isMuted = false
    private var isKannada = false
    private var lastRouteRequestAt = 0L
    private var category = "All"
    private var emergencyEntrance: LatLng? = null
    private var parkingStatus = "Parking availability unavailable"
    private val startupErrors = mutableListOf<String>()
    private var places = emptyList<CampusPlace>()
    private var routePoints = emptyList<LatLng>()
    private val closures = mutableListOf<List<LatLng>>()
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val allCategories = listOf("All", "Hospital", "Colleges", "Hostels", "Food", "Parking", "Other")
    private val dataColor = Color.rgb(217, 203, 168)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(9, 25, 47)
        window.navigationBarColor = Color.rgb(9, 25, 47)
        MapLibre.getInstance(this)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        tts = TextToSpeech(this, this)
        places = readCampus()
        readConfig()
        createScreen(savedInstanceState)
    }

    private fun createScreen(savedInstanceState: Bundle?) {
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(9, 25, 47))
        }
        mapView = MapView(this)
        root.addView(mapView, FrameLayout.LayoutParams(-1, -1))
        mapView.onCreate(savedInstanceState)
        mapView.getMapAsync { readyMap ->
            map = readyMap
            map.setStyle(Style.Builder().fromJson(mapStyleJson())) { style ->
                installMapData(style)
                applyBasemap()
                map.cameraPosition = CameraPosition.Builder()
                    .target(LatLng(13.3758, 77.0970))
                    .zoom(16.2)
                    .tilt(60.0)
                    .bearing(-18.0)
                    .build()
            }
        }

        val topPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.rgb(9, 31, 60), 16, 1)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        searchField = EditText(this).apply {
            setSingleLine(true)
            textSize = 15f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.rgb(155, 176, 200))
            hint = "Search buildings, departments..."
            background = null
            setPadding(dp(4), 0, dp(4), 0)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        }
        topPanel.addView(searchField, LinearLayout.LayoutParams(-1, dp(42)))
        categoryRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val categoryScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(0, dp(7), dp(60), 0)
            addView(categoryRow)
        }
        topPanel.addView(categoryScroll, LinearLayout.LayoutParams(-1, dp(48)))
        root.addView(topPanel, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply {
            setMargins(dp(8), dp(8), dp(8), 0)
        })

        resultList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.rgb(9, 31, 60), 14, 1)
        }
        resultsScroll = ScrollView(this).apply {
            visibility = View.GONE
            isFillViewport = true
            addView(resultList)
        }
        root.addView(resultsScroll, FrameLayout.LayoutParams(dp(270), dp(260), Gravity.TOP or Gravity.START).apply {
            setMargins(dp(8), dp(114), 0, 0)
        })

        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        languageButton = mobileText("ಕನ್ನಡ", 11f) { isKannada = !isKannada; updateLanguage() }
        modeButton = mobileText("3D", 12f) { toggle3d() }
        basemapButton = mobileText("Satellite", 10f) { toggleBasemap() }
        voiceButton = mobileText("🔊", 18f) { toggleMute() }
        val toolButtons = listOf(
            languageButton,
            modeButton,
            basemapButton,
            mobileText("⌖", 22f) { recenter() },
            mobileText("SOS", 12f, Color.rgb(178, 35, 29)) { showEmergency() },
            voiceButton
        )
        toolButtons.forEachIndexed { index, button ->
            if (index % 2 == 0) {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                tools.addView(row)
            }
            val row = tools.getChildAt(tools.childCount - 1) as LinearLayout
            val params = LinearLayout.LayoutParams(dp(46), dp(46)).apply {
                if (index % 2 == 1) leftMargin = dp(6)
                bottomMargin = dp(6)
            }
            row.addView(button, params)
        }
        root.addView(tools, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).apply {
            setMargins(0, dp(116), dp(8), 0)
        })

        val bottomCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.rgb(9, 31, 60), 17, 1)
            elevation = dp(8).toFloat()
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val destinationRow = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleColumn = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleColumn.addView(TextView(this).apply {
            text = "DESTINATION"
            textSize = 9f
            setTextColor(Color.rgb(157, 177, 202))
            letterSpacing = 0.1f
        })
        destinationLabel = TextView(this).apply {
            text = "Choose a campus destination"
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            maxLines = 2
        }
        titleColumn.addView(destinationLabel)
        destinationRow.addView(titleColumn, LinearLayout.LayoutParams(0, -2, 1f))
        startButton = Button(this).apply {
            text = "Start"
            isEnabled = false
            setOnClickListener { onStartStop() }
        }
        destinationRow.addView(startButton, LinearLayout.LayoutParams(dp(80), dp(46)))
        bottomCard.addView(destinationRow)
        val summary = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        distanceLabel = summaryText("—")
        timeLabel = summaryText("—")
        summary.addView(distanceLabel, LinearLayout.LayoutParams(dp(80), -2))
        summary.addView(timeLabel, LinearLayout.LayoutParams(dp(64), -2))
        bottomCard.addView(summary)
        instructionLabel = TextView(this).apply {
            text = "Select a place to begin"
            textSize = 12f
            setTextColor(Color.rgb(216, 231, 247))
            setPadding(0, dp(7), 0, 0)
        }
        bottomCard.addView(instructionLabel)
        root.addView(bottomCard, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            setMargins(dp(8), 0, dp(8), dp(8))
        })

        errorLabel = TextView(this).apply {
            visibility = View.GONE
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(122, 28, 22))
            background = rounded(Color.rgb(255, 246, 245), 10, 0)
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        root.addView(errorLabel, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            setMargins(dp(8), 0, dp(8), dp(174))
        })
        startupErrors.toList().forEach(::showError)
        startupErrors.clear()

        searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderResults(s?.toString().orEmpty(), resultsScroll)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })
        renderCategories()
        updateLanguage()
        setContentView(root)
    }

    private fun renderCategories() {
        categoryRow.removeAllViews()
        allCategories.forEach { item ->
            val label = translatedCategory(item)
            val chip = mobileText(label, 12f) {
                category = item
                renderCategories()
                renderMapPlaces()
                renderResults(searchField.text.toString(), resultsScroll)
            }
            chip.background = rounded(
                if (category == item) Color.rgb(54, 132, 218) else Color.rgb(10, 35, 69),
                24,
                1
            )
            categoryRow.addView(chip, LinearLayout.LayoutParams(-2, dp(38)).apply {
                rightMargin = dp(6)
            })
        }
    }

    private fun renderResults(query: String, container: ScrollView) {
        resultList.removeAllViews()
        val matches = places.filter {
            (category == "All" || it.category == category) &&
                (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true))
        }.take(12)
        matches.forEach { place ->
            val result = mobileText("${place.name} · ${translatedCategory(place.category)}", 14f) {
                selectPlace(place)
                container.visibility = View.GONE
                (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager)
                    .hideSoftInputFromWindow(searchField.windowToken, 0)
            }
            result.gravity = Gravity.CENTER_VERTICAL
            result.setPadding(dp(12), dp(10), dp(12), dp(10))
            resultList.addView(result, LinearLayout.LayoutParams(-1, dp(48)))
        }
        container.visibility = if (query.isNotBlank() && matches.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun selectPlace(place: CampusPlace) {
        selectedPlace = place
        destinationLabel.text = place.name
        startButton.isEnabled = true
        distanceLabel.text = "—"
        timeLabel.text = "—"
        instructionLabel.text = if (place.category == "Parking") {
            parkingStatus
        } else if (isKannada) {
            "ಪ್ರಯಾಣ ಆರಂಭಿಸಲು ಪ್ರಾರಂಭಿಸಿ"
        } else {
            "Ready to navigate"
        }
        if (::map.isInitialized) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(place.center, 18.0))
        }
    }

    private fun renderMapPlaces() {
        if (!::map.isInitialized) return
        val visible = places.filter { category == "All" || it.category == category }
        map.getStyle()?.getSourceAs<GeoJsonSource>("campus")?.setGeoJson(toFeatureCollection(visible))
    }

    private fun installMapData(style: Style) {
        style.addSource(GeoJsonSource("campus", toFeatureCollection(places)))
        val buildings = FillExtrusionLayer("campus-buildings", "campus")
        buildings.setProperties(
            fillExtrusionColor(dataColor),
            fillExtrusionHeight(Expression.get("height")),
            fillExtrusionOpacity(0.9f)
        )
        style.addLayer(buildings)
        val labels = SymbolLayer("campus-labels", "campus")
        labels.setProperties(
            textField(Expression.get("name")),
            textSize(11f),
            textColor(Color.rgb(16, 32, 25)),
            textHaloColor(Color.WHITE),
            textHaloWidth(1.5f)
        )
        style.addLayer(labels)

        style.addSource(GeoJsonSource("walking-route", emptyCollection()))
        val routeCasing = LineLayer("walking-route-casing", "walking-route")
        routeCasing.setProperties(lineColor(Color.WHITE), lineWidth(9f), lineOpacity(0.95f))
        style.addLayer(routeCasing)
        val routeLine = LineLayer("walking-route-line", "walking-route")
        routeLine.setProperties(lineColor(Color.rgb(36, 87, 214)), lineWidth(5f))
        style.addLayer(routeLine)

        style.addSource(GeoJsonSource("road-closures", closuresJson()))
        val closureLayer = LineLayer("road-closures-line", "road-closures")
        closureLayer.setProperties(lineColor(Color.rgb(217, 45, 32)), lineWidth(8f), lineOpacity(0.95f))
        style.addLayer(closureLayer)
    }

    private fun mapStyleJson(): String = """
        {
          "version": 8,
          "glyphs": "https://demotiles.maplibre.org/font/{fontstack}/{range}.pbf",
          "sources": {
            "satellite-base": {
              "type": "raster",
              "tiles": ["https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}"],
              "tileSize": 256,
              "maxzoom": 19,
              "attribution": "Imagery © Esri, Maxar, Earthstar Geographics, and the GIS User Community"
            },
            "street-base": {
              "type": "raster",
              "tiles": ["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],
              "tileSize": 256,
              "maxzoom": 19,
              "attribution": "© OpenStreetMap contributors"
            }
          },
          "layers": [
            {"id": "satellite-base", "type": "raster", "source": "satellite-base"},
            {"id": "street-base", "type": "raster", "source": "street-base", "layout": {"visibility": "none"}}
          ]
        }
    """.trimIndent()

    private fun toggleBasemap() {
        isSatellite = !isSatellite
        basemapButton.text = if (isSatellite) "Satellite" else "Streets"
        if (!::map.isInitialized) return
        applyBasemap()
    }

    private fun applyBasemap() {
        val style = map.getStyle() ?: return
        style.getLayer("satellite-base")?.setProperties(
            org.maplibre.android.style.layers.PropertyFactory.visibility(
                if (isSatellite) Property.VISIBLE else Property.NONE
            )
        )
        style.getLayer("street-base")?.setProperties(
            org.maplibre.android.style.layers.PropertyFactory.visibility(
                if (isSatellite) Property.NONE else Property.VISIBLE
            )
        )
    }

    private fun toggle3d() {
        is3d = !is3d
        modeButton.text = if (is3d) "3D" else "2D"
        if (::map.isInitialized) {
            map.animateCamera(CameraUpdateFactory.newCameraPosition(
                CameraPosition.Builder(map.cameraPosition)
                    .tilt(if (is3d) 60.0 else 0.0)
                    .build()
            ))
        }
    }

    private fun recenter() {
        val target = currentLocation?.let { LatLng(it.latitude, it.longitude) } ?: selectedPlace?.center
        if (target != null && ::map.isInitialized) {
            map.animateCamera(CameraUpdateFactory.newLatLngZoom(target, 17.0))
        } else {
            toast(if (isKannada) "ಮೊದಲು ಸ್ಥಳವನ್ನು ಆಯ್ಕೆಮಾಡಿ" else "Select a destination first")
        }
    }

    private fun showEmergency() {
        val entrance = emergencyEntrance
        if (entrance == null) {
            showError("Emergency entrance coordinates are not configured. Do not use this app for emergency services.")
            return
        }
        if (!::map.isInitialized) {
            showError("The campus map is still loading. Try again in a moment.")
            return
        }
        val hospital = places.firstOrNull { it.category == "Hospital" }
        if (hospital != null) selectPlace(hospital)
        map.animateCamera(CameraUpdateFactory.newLatLngZoom(entrance, 18.0))
        selectedPlace = CampusPlace("Hospital emergency entrance", "Hospital", emptyList(), entrance, false)
        destinationLabel.text = selectedPlace?.name
        startButton.isEnabled = true
        onStartStop()
    }

    private fun toggleMute() {
        isMuted = !isMuted
        voiceButton.text = if (isMuted) "🔇" else "🔊"
        if (isMuted) tts?.stop()
        toast(if (isMuted) "Voice guidance muted" else "Voice guidance enabled")
    }

    private fun onStartStop() {
        if (isNavigating) {
            stopNavigation()
            return
        }
        if (selectedPlace == null) return
        val prefs = getPreferences(Context.MODE_PRIVATE)
        if (!prefs.getBoolean("location-consent", false)) {
            AlertDialog.Builder(this)
                .setTitle("Use live location?")
                .setMessage("Your current position and destination are sent to the public walking router to calculate a route. This app does not store your location. Routes are guidance, not for emergencies.")
                .setNegativeButton("Not now", null)
                .setPositiveButton("Allow when I start") { _, _ ->
                    prefs.edit().putBoolean("location-consent", true).apply()
                    requestLocation()
                }
                .show()
        } else {
            requestLocation()
        }
    }

    private fun requestLocation() {
        val fine = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            requestPermissions(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
                LOCATION_PERMISSION_REQUEST
            )
            return
        }
        startLocationUpdates()
    }

    private fun startLocationUpdates() {
        try {
            isNavigating = true
            startButton.text = if (isKannada) "ನಿಲ್ಲಿಸು" else "Stop"
            instructionLabel.text = if (isKannada) "ಸ್ಥಳವನ್ನು ಪಡೆಯಲಾಗುತ್ತಿದೆ..." else "Getting your location..."
            val provider = if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                LocationManager.GPS_PROVIDER
            } else {
                LocationManager.NETWORK_PROVIDER
            }
            locationManager.requestLocationUpdates(provider, 3000L, 2f, this)
            locationManager.getLastKnownLocation(provider)?.let(::onLocationChanged)
        } catch (_: SecurityException) {
            showError("Location permission is needed for navigation.")
            isNavigating = false
            startButton.text = if (isKannada) "ಪ್ರಾರಂಭಿಸಿ" else "Start"
        } catch (error: IllegalArgumentException) {
            showError("Location provider is unavailable. Check location settings and try again.")
            isNavigating = false
            startButton.text = if (isKannada) "ಪ್ರಾರಂಭಿಸಿ" else "Start"
        }
    }

    private fun stopNavigation() {
        isNavigating = false
        try {
            locationManager.removeUpdates(this)
        } catch (_: SecurityException) {
            // Permission may have been revoked while navigation was active.
        }
        map.getStyle()?.getSourceAs<GeoJsonSource>("walking-route")?.setGeoJson(emptyCollection())
        routePoints = emptyList()
        startButton.text = if (isKannada) "ಪ್ರಾರಂಭಿಸಿ" else "Start"
        instructionLabel.text = if (isKannada) "ನ್ಯಾವಿಗೇಷನ್ ನಿಲ್ಲಿಸಲಾಗಿದೆ" else "Navigation stopped"
    }

    override fun onLocationChanged(location: Location) {
        currentLocation = location
        val point = LatLng(location.latitude, location.longitude)
        if (::map.isInitialized) {
            userMarker?.let(map::removeMarker)
            userMarker = map.addMarker(MarkerOptions().position(point).title("Your location"))
        }
        if (location.accuracy > 35f) {
            showError("GPS accuracy is weak. Move outdoors and wait for accuracy below 35 m.")
        } else {
            errorLabel.visibility = View.GONE
        }
        if (!isNavigating || !::map.isInitialized) return
        map.animateCamera(CameraUpdateFactory.newLatLng(point))
        val destination = selectedPlace ?: return
        val distance = FloatArray(1)
        Location.distanceBetween(
            location.latitude, location.longitude,
            destination.center.latitude, destination.center.longitude,
            distance
        )
        if (distance[0] <= 30f) {
            stopNavigation()
            val arrival = if (isKannada) "${destination.name} ತಲುಪಿದ್ದೀರಿ" else "You have arrived near ${destination.name}"
            instructionLabel.text = arrival
            speak(arrival)
        } else if (
            !routeInProgress &&
            (routePoints.isEmpty() || distanceFromRoute(location) > 25.0) &&
            android.os.SystemClock.elapsedRealtime() - lastRouteRequestAt >= 5000
        ) {
            requestWalkingRoute(location, destination)
        }
    }

    private fun requestWalkingRoute(origin: Location, destination: CampusPlace) {
        routeInProgress = true
        lastRouteRequestAt = android.os.SystemClock.elapsedRealtime()
        instructionLabel.text = if (isKannada) "ನಡಿಗೆ ಮಾರ್ಗ ಹುಡುಕಲಾಗುತ್ತಿದೆ..." else "Finding walking route..."
        worker.execute {
            var failure: String? = null
            var routeCoordinates: JSONArray? = null
            var distanceMeters = 0.0
            var maneuverText = "Continue on the marked path"
            try {
                val requestUrl = "https://routing.openstreetmap.de/routed-foot/route/v1/foot/" +
                    "${origin.longitude},${origin.latitude};${destination.center.longitude},${destination.center.latitude}" +
                    "?overview=full&geometries=geojson&steps=true&alternatives=true"
                val connection = URL(requestUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 12_000
                connection.readTimeout = 15_000
                try {
                    if (connection.responseCode !in 200..299) {
                        throw IOException("Router returned ${connection.responseCode}")
                    }
                    val response = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                    if (response.optString("code") != "Ok") throw IOException(response.optString("message", "No route found"))
                    val routes = response.getJSONArray("routes")
                    val route = (0 until routes.length())
                        .map { routes.getJSONObject(it) }
                        .firstOrNull { !intersectsClosure(it.getJSONObject("geometry").getJSONArray("coordinates")) }
                        ?: throw IOException("No route avoids the configured closed road")
                    routeCoordinates = route.getJSONObject("geometry").getJSONArray("coordinates")
                    distanceMeters = route.getDouble("distance")
                    val steps = route.optJSONArray("legs")?.optJSONObject(0)?.optJSONArray("steps")
                    val firstStep = steps?.optJSONObject(0)
                    val maneuver = firstStep?.optJSONObject("maneuver")
                    val turn = maneuver?.optString("modifier").orEmpty().replace("-", " ")
                    val road = firstStep?.optString("name").orEmpty()
                    maneuverText = when {
                        maneuver?.optString("type") == "arrive" -> "You have arrived"
                        road.isNotBlank() && turn.isNotBlank() -> "Turn $turn on $road"
                        road.isNotBlank() -> "Continue on $road"
                        turn.isNotBlank() -> "Turn $turn"
                        else -> "Continue on the marked path"
                    }
                } finally {
                    connection.disconnect()
                }
            } catch (error: Exception) {
                failure = error.message ?: "Routing service is unavailable"
            }
            mainHandler.post {
                routeInProgress = false
                if (!isNavigating) return@post
                if (failure != null || routeCoordinates == null) {
                    map.getStyle()?.getSourceAs<GeoJsonSource>("walking-route")?.setGeoJson(emptyCollection())
                    showError("No walking route was found. Check your internet connection and try again.")
                    instructionLabel.text = if (isKannada) "ಮಾರ್ಗ ಲಭ್ಯವಿಲ್ಲ" else "Route unavailable"
                    return@post
                }
                map.getStyle()?.getSourceAs<GeoJsonSource>("walking-route")
                    ?.setGeoJson(lineFeatureCollection(routeCoordinates!!))
                routePoints = (0 until routeCoordinates!!.length()).mapNotNull { index ->
                    val coordinate = routeCoordinates!!.optJSONArray(index) ?: return@mapNotNull null
                    if (coordinate.length() < 2) null else LatLng(coordinate.getDouble(1), coordinate.getDouble(0))
                }
                distanceLabel.text = if (distanceMeters >= 1000) {
                    String.format(Locale.US, "%.1f km", distanceMeters / 1000)
                } else {
                    "${distanceMeters.roundToInt()} m"
                }
                timeLabel.text = "${max(1, (distanceMeters / 75).roundToInt())} min"
                val translatedTurn = if (isKannada) translateTurn(maneuverText) else maneuverText
                instructionLabel.text = translatedTurn
                speak(translatedTurn)
            }
        }
    }

    private fun intersectsClosure(route: JSONArray): Boolean {
        if (closures.isEmpty()) return false
        for (index in 0 until route.length()) {
            val point = route.getJSONArray(index)
            val longitude = point.getDouble(0)
            val latitude = point.getDouble(1)
            if (closures.any { line -> line.zipWithNext().any { segment ->
                    pointToSegmentMeters(longitude, latitude, segment.first, segment.second) < 12.0
                } }) return true
        }
        return false
    }

    private fun distanceFromRoute(location: Location): Double {
        val points = routePoints
        if (points.size < 2) return Double.POSITIVE_INFINITY
        return points.zipWithNext().minOf { segment ->
            pointToSegmentMeters(location.longitude, location.latitude, segment.first, segment.second)
        }
    }

    private fun pointToSegmentMeters(
        longitude: Double,
        latitude: Double,
        start: LatLng,
        end: LatLng
    ): Double {
        val scale = cos(Math.toRadians(latitude))
        val px = longitude * scale
        val py = latitude
        val ax = start.longitude * scale
        val ay = start.latitude
        val bx = end.longitude * scale
        val by = end.latitude
        val dx = bx - ax
        val dy = by - ay
        val t = if (dx == 0.0 && dy == 0.0) 0.0 else
            (((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
        val longitudeMeters = 111_320.0 * scale
        val x = (px - (ax + t * dx)) * longitudeMeters
        val y = (py - (ay + t * dy)) * 110_540.0
        return kotlin.math.sqrt(x * x + y * y)
    }

    private fun readCampus(): List<CampusPlace> {
        val result = mutableListOf<CampusPlace>()
        try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            assets.open("Digital_Twin.kml").use { input ->
                parser.setInput(input, "UTF-8")
                var inPlacemark = false
                var hasPolygon = false
                var placeName = ""
                var coordinates = ""
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (parser.name) {
                            "Placemark" -> {
                                inPlacemark = true
                                hasPolygon = false
                                placeName = ""
                                coordinates = ""
                            }
                            "Polygon" -> if (inPlacemark) hasPolygon = true
                            "name" -> if (inPlacemark) placeName = parser.nextText().trim()
                            "coordinates" -> if (inPlacemark && hasPolygon) coordinates = parser.nextText().trim()
                        }
                        XmlPullParser.END_TAG -> if (parser.name == "Placemark" && inPlacemark) {
                            val ring = coordinates.split(Regex("\\s+")).mapNotNull { item ->
                                val parts = item.split(",")
                                if (parts.size < 2) null else {
                                    val longitude = parts[0].toDoubleOrNull()
                                    val latitude = parts[1].toDoubleOrNull()
                                    if (longitude == null || latitude == null) null else LatLng(latitude, longitude)
                                }
                            }
                            if (hasPolygon && ring.size >= 3 && !placeName.equals("col", true) && !placeName.equals("road", true)) {
                                val center = LatLng(
                                    ring.map { it.latitude }.average(),
                                    ring.map { it.longitude }.average()
                                )
                                result.add(
                                    CampusPlace(
                                        placeName,
                                        categoryFor(placeName),
                                        ring,
                                        center,
                                        placeName.matches(Regex("hockey|basket|football|park|field", RegexOption.IGNORE_CASE))
                                    )
                                )
                            }
                            inPlacemark = false
                        }
                    }
                    event = parser.next()
                }
            }
        } catch (error: Exception) {
            showError("Campus map data could not be loaded: ${error.message ?: "invalid KML"}")
        }
        if (result.isEmpty()) showError("No campus areas were found in Digital_Twin.kml.")
        return result
    }

    private fun readConfig() {
        try {
            val config = JSONObject(assets.open("campus-config.json").bufferedReader().use { it.readText() })
            val entrance = config.optJSONArray("emergencyEntrance")
            if (entrance != null && entrance.length() >= 2 &&
                !entrance.isNull(0) && !entrance.isNull(1)) {
                emergencyEntrance = LatLng(entrance.getDouble(1), entrance.getDouble(0))
            }
            val parking = config.optJSONObject("parking")
            if (parking != null && !parking.isNull("available")) {
                parkingStatus = "${parking.opt("available")}/${parking.opt("capacity")} spaces available"
            }
            val closureList = config.optJSONArray("roadClosures") ?: return
            for (i in 0 until closureList.length()) {
                val coordinates = closureList.getJSONObject(i).optJSONArray("coordinates") ?: continue
                val line = (0 until coordinates.length()).mapNotNull { index ->
                    val pair = coordinates.optJSONArray(index) ?: return@mapNotNull null
                    if (pair.length() < 2) null else LatLng(pair.getDouble(1), pair.getDouble(0))
                }
                if (line.size >= 2) closures.add(line)
            }
        } catch (error: Exception) {
            showError("Campus configuration could not be read: ${error.message ?: "invalid JSON"}")
        }
    }

    private fun toFeatureCollection(items: List<CampusPlace>): String {
        val features = JSONArray()
        items.forEach { place ->
            val ring = JSONArray()
            place.ring.forEach { ring.put(JSONArray().put(it.longitude).put(it.latitude)) }
            val first = place.ring.first()
            val last = place.ring.last()
            if (first.latitude != last.latitude || first.longitude != last.longitude) {
                ring.put(JSONArray().put(first.longitude).put(first.latitude))
            }
            val properties = JSONObject()
                .put("name", place.name)
                .put("category", place.category)
                .put("height", if (place.isFlat) 0.5 else 12.8)
            val geometry = JSONObject()
                .put("type", "Polygon")
                .put("coordinates", JSONArray().put(ring))
            features.put(JSONObject().put("type", "Feature").put("properties", properties).put("geometry", geometry))
        }
        return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
    }

    private fun closuresJson(): String {
        val features = JSONArray()
        closures.forEach { line ->
            val coordinates = JSONArray()
            line.forEach { coordinates.put(JSONArray().put(it.longitude).put(it.latitude)) }
            features.put(JSONObject().put("type", "Feature")
                .put("properties", JSONObject())
                .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coordinates)))
        }
        return JSONObject().put("type", "FeatureCollection").put("features", features).toString()
    }

    private fun emptyCollection(): String =
        JSONObject().put("type", "FeatureCollection").put("features", JSONArray()).toString()

    private fun lineFeatureCollection(coordinates: JSONArray): String =
        JSONObject().put("type", "FeatureCollection")
            .put("features", JSONArray().put(
                JSONObject().put("type", "Feature")
                    .put("properties", JSONObject())
                    .put("geometry", JSONObject().put("type", "LineString").put("coordinates", coordinates))
            )).toString()

    private fun categoryFor(name: String): String = when {
        Regex("hospital|medical", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "Hospital"
        Regex("engg|polytechnic|nursing|ahs|iti|mba", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "Colleges"
        Regex("hostel|obh|nbh|girls hostel|quater", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "Hostels"
        Regex("canteen|mess", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "Food"
        Regex("parking", RegexOption.IGNORE_CASE).containsMatchIn(name) -> "Parking"
        else -> "Other"
    }

    private fun updateLanguage() {
        if (categoryRow.childCount > 0) renderCategories()
        languageButton.text = if (isKannada) "EN" else "ಕನ್ನಡ"
        searchField.hint = if (isKannada) "ಕಟ್ಟಡಗಳು, ವಿಭಾಗಗಳನ್ನು ಹುಡುಕಿ..." else "Search buildings, departments..."
        (categoryRow.parent as? HorizontalScrollView)?.scrollTo(0, 0)
        if (selectedPlace == null) {
            destinationLabel.text = if (isKannada) "ಕ್ಯಾಂಪಸ್ ಸ್ಥಳವನ್ನು ಆಯ್ಕೆಮಾಡಿ" else "Choose a campus destination"
            instructionLabel.text = if (isKannada) "ಆರಂಭಿಸಲು ಸ್ಥಳವನ್ನು ಆಯ್ಕೆಮಾಡಿ" else "Select a place to begin"
        }
        startButton.text = when {
            isNavigating && isKannada -> "ನಿಲ್ಲಿಸು"
            isNavigating -> "Stop"
            isKannada -> "ಪ್ರಾರಂಭಿಸಿ"
            else -> "Start"
        }
    }

    private fun translatedCategory(value: String): String {
        if (!isKannada) return value
        return when (value) {
            "All" -> "ಎಲ್ಲ"
            "Hospital" -> "ಆಸ್ಪತ್ರೆ"
            "Colleges" -> "ಕಾಲೇಜು"
            "Hostels" -> "ವಸತಿ"
            "Food" -> "ಆಹಾರ"
            "Parking" -> "ಪಾರ್ಕಿಂಗ್"
            else -> "ಇತರೆ"
        }
    }

    private fun translateTurn(text: String): String = when {
        text.contains("left", true) -> "ಎಡಕ್ಕೆ ತಿರುಗಿ"
        text.contains("right", true) -> "ಬಲಕ್ಕೆ ತಿರುಗಿ"
        text.contains("arrived", true) -> "ನೀವು ಗಮ್ಯಸ್ಥಾನಕ್ಕೆ ತಲುಪಿದ್ದೀರಿ"
        else -> "ಗುರುತಿಸಿದ ಹಾದಿಯಲ್ಲಿ ಮುಂದುವರಿಯಿರಿ"
    }

    private fun speak(text: String) {
        if (isMuted) return
        tts?.language = if (isKannada) Locale("kn", "IN") else Locale("en", "IN")
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "campus-guidance")
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts?.language = Locale("en", "IN")
        }
    }

    private fun showError(message: String) {
        if (!::errorLabel.isInitialized) {
            startupErrors.add(message)
            return
        }
        errorLabel.text = message
        errorLabel.visibility = View.VISIBLE
        mainHandler.removeCallbacksAndMessages(ERROR_HIDE_TOKEN)
        mainHandler.postAtTime({ errorLabel.visibility = View.GONE }, ERROR_HIDE_TOKEN, android.os.SystemClock.uptimeMillis() + 7000)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun mobileText(
        label: String,
        size: Float,
        color: Int = Color.WHITE,
        action: () -> Unit
    ): TextView = TextView(this).apply {
        text = label
        textSize = size
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        background = rounded(color, 12, 1)
        setOnClickListener { action() }
    }

    private fun summaryText(value: String) = TextView(this).apply {
        text = value
        textSize = 12f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.rgb(216, 231, 247))
    }

    private fun rounded(color: Int, radiusDp: Int, strokeDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeDp > 0) setStroke(dp(strokeDp), Color.argb(65, 145, 196, 255))
        }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, results)
        if (requestCode == LOCATION_PERMISSION_REQUEST) {
            if (results.any { it == PackageManager.PERMISSION_GRANTED }) startLocationUpdates()
            else showError("Location permission was denied. Allow it in Android app settings to navigate.")
        }
    }

    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
    override fun onProviderEnabled(provider: String) = Unit
    override fun onProviderDisabled(provider: String) {
        if (isNavigating) showError("Location provider is disabled. Turn on Android location services.")
    }

    override fun onStart() {
        super.onStart()
        if (::mapView.isInitialized) mapView.onStart()
    }

    override fun onResume() {
        super.onResume()
        if (::mapView.isInitialized) mapView.onResume()
        if (isNavigating) {
            val granted = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (granted) startLocationUpdates()
        }
    }

    override fun onPause() {
        if (isNavigating) {
            try {
                locationManager.removeUpdates(this)
            } catch (_: SecurityException) {
                isNavigating = false
            }
        }
        if (::mapView.isInitialized) mapView.onPause()
        super.onPause()
    }

    override fun onStop() {
        if (::mapView.isInitialized) mapView.onStop()
        super.onStop()
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (::mapView.isInitialized) mapView.onLowMemory()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::mapView.isInitialized) mapView.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        try {
            locationManager.removeUpdates(this)
        } catch (_: SecurityException) {
            // Location permission may have been revoked.
        }
        tts?.stop()
        tts?.shutdown()
        worker.shutdownNow()
        if (::mapView.isInitialized) mapView.onDestroy()
        super.onDestroy()
    }

    companion object {
        private const val LOCATION_PERMISSION_REQUEST = 100
        private val ERROR_HIDE_TOKEN = Any()
    }
}
