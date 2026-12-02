package com.lorryowner.app.network

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.util.Log
import com.google.android.gms.maps.model.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Safe, zero-crash coordinate resolver for trip origins and destinations.
 *
 * Utilizes Android's native [Geocoder] when online/available, and falls back to an
 * authoritative dictionary of South Indian and national logistics corridors and hubs.
 */
object CityCoordinateResolver {

    private const val TAG = "CityCoordinateResolver"
    private val reverseGeocodeCache = ConcurrentHashMap<String, String>()

    private val CITY_COORDINATES = mapOf(
        "tadipatri" to LatLng(14.9123, 78.0125),
        "tadipati" to LatLng(14.9123, 78.0125),
        "tadpatri" to LatLng(14.9123, 78.0125),
        "tadipathri" to LatLng(14.9123, 78.0125),
        "hyderabad" to LatLng(17.3850, 78.4867),
        "secunderabad" to LatLng(17.4399, 78.4983),
        "kurnool" to LatLng(15.8281, 78.0373),
        "kurnul" to LatLng(15.8281, 78.0373),
        "anantapur" to LatLng(14.6819, 77.6006),
        "ananthapur" to LatLng(14.6819, 77.6006),
        "anantapuram" to LatLng(14.6819, 77.6006),
        "ananthapuram" to LatLng(14.6819, 77.6006),
        "atp" to LatLng(14.6819, 77.6006),
        "kadapa" to LatLng(14.4674, 78.8241),
        "cudappah" to LatLng(14.4674, 78.8241),
        "cuddapah" to LatLng(14.4674, 78.8241),
        "bengaluru" to LatLng(12.9716, 77.5946),
        "bangalore" to LatLng(12.9716, 77.5946),
        "vijayawada" to LatLng(16.5062, 80.6480),
        "bezawada" to LatLng(16.5062, 80.6480),
        "guntur" to LatLng(16.3067, 80.4365),
        "gunturu" to LatLng(16.3067, 80.4365),
        "nellore" to LatLng(14.4426, 79.9865),
        "nellur" to LatLng(14.4426, 79.9865),
        "tirupati" to LatLng(13.6288, 79.4192),
        "tirupathi" to LatLng(13.6288, 79.4192),
        "visakhapatnam" to LatLng(17.6868, 83.2185),
        "visakapatnam" to LatLng(17.6868, 83.2185),
        "vizag" to LatLng(17.6868, 83.2185),
        "rajahmundry" to LatLng(17.0005, 81.8040),
        "rajamundry" to LatLng(17.0005, 81.8040),
        "rajamahendravaram" to LatLng(17.0005, 81.8040),
        "kakinada" to LatLng(16.9891, 82.2475),
        "ongole" to LatLng(15.5057, 80.0499),
        "ongolu" to LatLng(15.5057, 80.0499),
        "chittoor" to LatLng(13.2172, 79.1003),
        "chittur" to LatLng(13.2172, 79.1003),
        "hindupur" to LatLng(13.8289, 77.4919),
        "hindupuram" to LatLng(13.8289, 77.4919),
        "dharmavaram" to LatLng(14.4137, 77.7126),
        "warangal" to LatLng(17.9784, 79.5941),
        "nizamabad" to LatLng(18.6725, 78.0941),
        "karimnagar" to LatLng(18.4386, 79.1288),
        "mahbubnagar" to LatLng(16.7488, 77.9856),
        "mahabubnagar" to LatLng(16.7488, 77.9856),
        "nalgonda" to LatLng(17.0575, 79.2684),
        "khammam" to LatLng(17.2473, 80.1514),
        "raichur" to LatLng(16.2076, 77.3463),
        "bellary" to LatLng(15.1394, 76.9214),
        "ballari" to LatLng(15.1394, 76.9214),
        "hubli" to LatLng(15.3647, 75.1240),
        "hubballi" to LatLng(15.3647, 75.1240),
        "nandyal" to LatLng(15.4886, 78.4836),
        "proddatur" to LatLng(14.7526, 78.5522),
        "gooty" to LatLng(15.1147, 77.6366),
        "dhone" to LatLng(15.4200, 77.8700),
        "chennai" to LatLng(13.0827, 80.2707),
        "mumbai" to LatLng(19.0760, 72.8777),
        "pune" to LatLng(18.5204, 73.8567),
        "delhi" to LatLng(28.6139, 77.2090),
        "shamshabad" to LatLng(17.2543, 78.4311),
        "shadnagar" to LatLng(17.0673, 78.2073),
        "jadcherla" to LatLng(16.7667, 78.1333)
    )

    /**
     * Resolves location string into LatLng coordinates.
     */
    fun resolveCoordinates(context: Context?, locationName: String?): LatLng {
        if (locationName.isNullOrBlank()) {
            return CITY_COORDINATES["hyderabad"]!!
        }

        val cleaned = locationName.trim()

        // 1. Check local lookup table first for instant response
        val directMatch = findInLookupTable(cleaned)
        if (directMatch != null) {
            return directMatch
        }

        // 2. Try native Android Geocoder if context is provided
        if (context != null) {
            try {
                if (Geocoder.isPresent()) {
                    val geocoder = Geocoder(context, Locale.getDefault())
                    val addresses = geocoder.getFromLocationName(cleaned, 1)
                    if (!addresses.isNullOrEmpty()) {
                        val addr = addresses[0]
                        return LatLng(addr.latitude, addr.longitude)
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Geocoder lookup failed for '$cleaned': ${e.message}")
            }
        }

        // 3. Fallback to default central hub
        return CITY_COORDINATES["hyderabad"]!!
    }

    /**
     * Resolves location purely from lookup dictionary (test-safe without Context).
     */
    fun resolveCityCoordinates(locationName: String?): LatLng {
        return resolveCoordinates(null, locationName)
    }

    fun findInLookupTable(locationName: String?): LatLng? {
        if (locationName.isNullOrBlank()) return null
        val lower = locationName.lowercase(Locale.ROOT).trim()
        for ((city, latLng) in CITY_COORDINATES) {
            if (lower.contains(city)) {
                return latLng
            }
        }
        return null
    }

    /**
     * Rounds coordinates to ~110m precision (3 decimal places) so nearby GPS jitter
     * reuses cached reverse-geocoded place names instead of spamming Geocoder calls.
     */
    fun coordinateCacheKey(latitude: Double, longitude: Double): String {
        val latKey = (latitude * 1000.0).roundToLong()
        val lonKey = (longitude * 1000.0).roundToLong()
        return "$latKey,$lonKey"
    }

    fun formatCoordinatesFallback(latitude: Double, longitude: Double): String {
        val latDir = if (latitude >= 0) "N" else "S"
        val lonDir = if (longitude >= 0) "E" else "W"
        return String.format(Locale.US, "%.4f°%s, %.4f°%s", abs(latitude), latDir, abs(longitude), lonDir)
    }

    fun formatAddressText(
        subLocality: String?,
        thoroughfare: String?,
        locality: String?,
        subAdminArea: String?,
        adminArea: String?,
        featureName: String?
    ): String? {
        val area = listOfNotNull(subLocality, thoroughfare)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.equals("Unnamed Road", ignoreCase = true) }

        val city = listOfNotNull(locality, subAdminArea)
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.equals(area, ignoreCase = true) }

        val state = adminArea?.trim()?.takeIf { it.isNotEmpty() && !it.equals(city, ignoreCase = true) }

        return when {
            area != null && city != null && area.length <= 28 -> "$area, $city"
            city != null && state != null -> "$city, $state"
            city != null -> city
            area != null && state != null -> "$area, $state"
            area != null -> area
            featureName != null && featureName.isNotBlank() && state != null -> "${featureName.trim()}, $state"
            state != null -> state
            else -> null
        }
    }

    /**
     * Converts valid GPS coordinates into a human-readable location using Android's [Geocoder].
     * Uses an in-memory rounded coordinate cache (~110m radius) and gracefully returns null if
     * Geocoder or network is unavailable so callers can preserve backend/coordinate fallbacks.
     */
    suspend fun reverseGeocodeLocation(
        context: Context?,
        latitude: Double,
        longitude: Double
    ): String? {
        if (latitude.isNaN() || longitude.isNaN()) return null
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
        if (abs(latitude) < 0.0001 && abs(longitude) < 0.0001) return null

        val key = coordinateCacheKey(latitude, longitude)
        reverseGeocodeCache[key]?.let { return it }

        if (context == null) return null

        val resolved: String? = withContext(Dispatchers.IO) {
            try {
                if (!Geocoder.isPresent()) return@withContext null
                val geocoder = Geocoder(context, Locale.getDefault())
                val address = fetchFirstAddress(geocoder, latitude, longitude) ?: return@withContext null
                formatAddressText(
                    subLocality = address.subLocality,
                    thoroughfare = address.thoroughfare,
                    locality = address.locality,
                    subAdminArea = address.subAdminArea,
                    adminArea = address.adminArea,
                    featureName = address.featureName
                )
            } catch (e: Exception) {
                Log.d(TAG, "Reverse geocoding failed for ($latitude, $longitude): ${e.message}")
                null
            }
        }

        if (!resolved.isNullOrBlank()) {
            reverseGeocodeCache[key] = resolved
        }
        return resolved
    }

    private suspend fun fetchFirstAddress(
        geocoder: Geocoder,
        latitude: Double,
        longitude: Double
    ): Address? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(4000L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        geocoder.getFromLocation(latitude, longitude, 1) { addresses ->
                            if (cont.isActive) {
                                cont.resume(addresses.firstOrNull())
                            }
                        }
                    } catch (e: Exception) {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
        }
    }
}
