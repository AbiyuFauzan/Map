package com.example.mapapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Button
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline

class MainActivity : AppCompatActivity() {

    private lateinit var mapView: MapView
    private lateinit var etOrigin: TextInputEditText
    private lateinit var etDestination: TextInputEditText
    private lateinit var btnSearchRoute: Button
    private lateinit var btnReset: Button
    private lateinit var rvRoutes: RecyclerView

    private lateinit var routeAdapter: RouteAdapter
    private val client = OkHttpClient()
    private val scope = CoroutineScope(Dispatchers.Main + Job())

    private var currentPolyline: Polyline? = null
    private val routeOptionsList = mutableListOf<RouteOption>()

    private val defaultCenter = GeoPoint(-7.9666, 112.6326) // Malang

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState) // 1. Wajib di baris paling atas

        // 2. Set User-Agent & Load Config SEBELUM setContentView
        Configuration.getInstance().userAgentValue = packageName
        Configuration.getInstance().load(applicationContext, getPreferences(MODE_PRIVATE))

        setContentView(R.layout.activity_main) // 3. Baru set layout

        checkPermissions()
        initViews()
        setupMap()
        setupListeners()
    }

    private fun checkPermissions() {
        val permissions = arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.WRITE_EXTERNAL_STORAGE
        )
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, permissions, 1)
        }
    }

    private fun initViews() {
        mapView = findViewById(R.id.mapView)
        etOrigin = findViewById(R.id.etOrigin)
        etDestination = findViewById(R.id.etDestination)
        btnSearchRoute = findViewById(R.id.btnSearchRoute)
        btnReset = findViewById(R.id.btnReset)
        rvRoutes = findViewById(R.id.rvRoutes)

        rvRoutes.layoutManager = LinearLayoutManager(this)
        routeAdapter = RouteAdapter(routeOptionsList, "driving") { selectedRoute ->
            drawRouteOnMap(selectedRoute)
        }
        rvRoutes.adapter = routeAdapter
    }

    private fun setupMap() {
        // Menggunakan CartoDB Positron (Sangat stabil, bersih, dan tidak pernah memblokir osmdroid)
        val cartoTileSource = org.osmdroid.tileprovider.tilesource.XYTileSource(
            "CartoDB_Positron",
            0, 19, 256, ".png",
            arrayOf(
                "https://a.basemaps.cartocdn.com/light_all/",
                "https://b.basemaps.cartocdn.com/light_all/",
                "https://c.basemaps.cartocdn.com/light_all/"
            )
        )
        mapView.setTileSource(cartoTileSource)
        mapView.setMultiTouchControls(true)
        mapView.controller.setZoom(14.0)
        mapView.controller.setCenter(defaultCenter)
    }

    private fun setupListeners() {
        btnSearchRoute.setOnClickListener {
            val originStr = etOrigin.text.toString().trim()
            val destStr = etDestination.text.toString().trim()

            if (originStr.isEmpty() || destStr.isEmpty()) {
                Toast.makeText(this, "Asal dan Tujuan harus diisi", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Contoh koordinat dummy statis Malang -> Surabaya jika input teks
            // Atau Anda bisa menggantinya dengan Geocoder jika ingin bebas
            val startPoint = GeoPoint(-7.9666, 112.6326) // Malang
            val endPoint = GeoPoint(-7.2575, 112.7521)   // Surabaya

            fetchRouteFromOSRM(startPoint, endPoint)
        }

        btnSearchRoute.setOnClickListener {
            val originStr = etOrigin.text.toString().trim()
            val destStr = etDestination.text.toString().trim()

            if (originStr.isEmpty() || destStr.isEmpty()) {
                Toast.makeText(this, "Asal dan Tujuan harus diisi", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            // Mengubah teks kota (misal: "Malang" atau "Kediri") menjadi koordinat GPS asli
            scope.launch(Dispatchers.IO) {
                try {
                    val geocoder = android.location.Geocoder(this@MainActivity, java.util.Locale.getDefault())

                    // Ambil koordinat Asal
                    val originAddresses = geocoder.getFromLocationName(originStr, 1)
                    // Ambil koordinat Tujuan
                    val destAddresses = geocoder.getFromLocationName(destStr, 1)

                    if (!originAddresses.isNullOrEmpty() && !destAddresses.isNullOrEmpty()) {
                        val startPoint = GeoPoint(originAddresses[0].latitude, originAddresses[0].longitude)
                        val endPoint = GeoPoint(destAddresses[0].latitude, destAddresses[0].longitude)

                        // Jalankan pencarian rute OSRM dengan koordinat dinamis
                        fetchRouteFromOSRM(startPoint, endPoint)
                    } else {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@MainActivity, "Lokasi tidak ditemukan, coba nama kota/tempat lain", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "Gagal memproses lokasi: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    private fun fetchRouteFromOSRM(start: GeoPoint, end: GeoPoint) {
        // OSRM Public Server (Gratis, Tanpa API Key)
        val url = "https://router.project-osrm.org/route/v1/driving/${start.longitude},${start.latitude};${end.longitude},${end.latitude}?overview=full&geometries=polyline"

        scope.launch(Dispatchers.IO) {
            try {
                val request = Request.Builder().url(url).get().build()
                val response = client.newCall(request).execute()
                val bodyStr = response.body()?.string()

                if (response.isSuccessful && bodyStr != null) {
                    val json = JSONObject(bodyStr)
                    val routesArray = json.optJSONArray("routes")

                    if (routesArray != null && routesArray.length() > 0) {
                        val parsedRoutes = mutableListOf<RouteOption>()

                        for (i in 0 until routesArray.length()) {
                            val routeObj = routesArray.getJSONObject(i)
                            val distanceMeters = routeObj.optDouble("distance", 0.0)
                            val durationSeconds = routeObj.optDouble("duration", 0.0)
                            val encodedPolyline = routeObj.optString("geometry")

                            val distanceKm = String.format("%.1f km", distanceMeters / 1000.0)
                            val durationMin = "${Math.round(durationSeconds / 60.0)} mins"

                            val decodedPoints = PolylineDecoder.decode(encodedPolyline)

                            parsedRoutes.add(
                                RouteOption(
                                    routeIndex = i,
                                    summaryVia = "Jalur Utama OSRM",
                                    distanceText = distanceKm,
                                    durationText = durationMin,
                                    polylinePoints = decodedPoints
                                )
                            )
                        }

                        withContext(Dispatchers.Main) {
                            routeOptionsList.clear()
                            routeOptionsList.addAll(parsedRoutes)
                            routeAdapter.updateRoutes(routeOptionsList)

                            if (parsedRoutes.isNotEmpty()) {
                                drawRouteOnMap(parsedRoutes[0])
                            }
                            Toast.makeText(this@MainActivity, "Rute Berhasil Didapatkan!", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@MainActivity, "Rute tidak ditemukan", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(this@MainActivity, "Gagal terhubung ke server OSRM", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(this@MainActivity, "Error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun drawRouteOnMap(route: RouteOption) {
        currentPolyline?.let { mapView.overlays.remove(it) }
        mapView.overlays.clear()

        // Tambah Marker Awal & Tujuan
        if (route.polylinePoints.isNotEmpty()) {
            val startMarker = Marker(mapView).apply {
                position = route.polylinePoints.first()
                title = "Asal"
            }
            val endMarker = Marker(mapView).apply {
                position = route.polylinePoints.last()
                title = "Tujuan"
            }
            mapView.overlays.add(startMarker)
            mapView.overlays.add(endMarker)
        }

        // Gambar Garis Polyline Rute
        val polyline = Polyline().apply {
            setPoints(route.polylinePoints)
            outlinePaint.color = android.graphics.Color.BLUE
            outlinePaint.strokeWidth = 12f
        }

        currentPolyline = polyline
        mapView.overlays.add(polyline)

        if (route.polylinePoints.isNotEmpty()) {
            mapView.controller.setZoom(11.0)
            mapView.controller.setCenter(route.polylinePoints.first())
        }

        mapView.invalidate()
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
    }
}