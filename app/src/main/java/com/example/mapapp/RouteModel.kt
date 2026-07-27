package com.example.mapapp

import org.osmdroid.util.GeoPoint

data class RouteOption(
    val routeIndex: Int,
    val summaryVia: String,
    val distanceText: String,
    val durationText: String,
    val polylinePoints: List<GeoPoint>
)