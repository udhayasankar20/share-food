package com.example.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await

data class GeoPointSnapshot(
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val isLiveGps: Boolean
)

val CommunityHubPresets = listOf(
    GeoPointSnapshot(37.7749, -122.4194, "Mission & Market Hub, SF", false),
    GeoPointSnapshot(37.7842, -122.4075, "SoMa Community Pantry, SF", false),
    GeoPointSnapshot(37.7648, -122.4310, "Castro Neighborhood Kitchen", false),
    GeoPointSnapshot(40.7128, -74.0060, "Lower Manhattan Food Rescue", false)
)

fun hasLocationPermission(context: Context): Boolean {
    val fineGranted = ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val coarseGranted = ContextCompat.checkSelfPermission(
        context,
        android.Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return fineGranted || coarseGranted
}

@SuppressLint("MissingPermission")
suspend fun fetchCurrentLocationOrNull(context: Context): GeoPointSnapshot? {
    if (!hasLocationPermission(context)) return null
    return try {
        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        val loc = fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
            ?: fusedClient.lastLocation.await()
        loc?.let {
            GeoPointSnapshot(
                latitude = it.latitude,
                longitude = it.longitude,
                label = "Current GPS (${String.format("%.4f", it.latitude)}, ${String.format("%.4f", it.longitude)})",
                isLiveGps = true
            )
        }
    } catch (_: Exception) {
        null
    }
}
