package com.lorryowner.app.ui.owner

import com.lorryowner.app.network.CityCoordinateResolver
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class DashboardVehicleCategory {
    RUNNING,
    STOPPED,
    READY
}

enum class GpsDisplayState {
    LIVE,
    STALE,
    UPDATING,
    UNAVAILABLE
}

data class DashboardVehicleCardUiState(
    val lorryId: Long,
    val registrationNumber: String,
    val makeModel: String,
    val capacityTons: Double,
    val operationalStatus: String,
    val category: DashboardVehicleCategory,
    val driverName: String?,
    val driverPhone: String?,
    val activeTripId: Long? = null,
    val activeTripReference: String? = null,
    val originLocation: String? = null,
    val destinationLocation: String? = null,
    val tripEtaFormatted: String? = null,
    val gpsDisplayState: GpsDisplayState = GpsDisplayState.UNAVAILABLE,
    val currentLocationText: String = "Location unavailable",
    val lastGpsUpdateIso: String? = null,
    val lastGpsUpdateFormatted: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val speedKmh: Double? = null,
    val distanceTravelledKm: Double? = null,
    val remainingDistanceKm: Double? = null,
    val lastTripDateIso: String? = null,
    val lastTripDateFormatted: String? = null,
    val notes: String? = null
)

data class MergedDashboardFleetResult(
    val summary: FleetOverviewState,
    val runningVehicles: List<DashboardVehicleCardUiState>,
    val stoppedVehicles: List<DashboardVehicleCardUiState>,
    val readyVehicles: List<DashboardVehicleCardUiState>
)

object FleetDashboardMapper {

    const val LIVE_THRESHOLD_SECONDS = 90L

    private val IST_ZONE: ZoneId = ZoneId.of("Asia/Kolkata")
    private val TIME_ONLY_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH).withZone(IST_ZONE)
    private val DATE_TIME_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("dd MMM, hh:mm a", Locale.ENGLISH).withZone(IST_ZONE)

    fun classifyCategory(lorry: LorryCardUiState): DashboardVehicleCategory {
        val isRunning = lorry.running || lorry.operationalStatus.equals("ON_TRIP", ignoreCase = true)
        return when {
            isRunning -> DashboardVehicleCategory.RUNNING
            lorry.operationalStatus.equals("AVAILABLE", ignoreCase = true) -> DashboardVehicleCategory.READY
            else -> DashboardVehicleCategory.STOPPED
        }
    }

    /**
     * Merges authoritative fleet inventory (/api/owner/lorries) with live GPS tracking state
     * (/api/owner/tracking/running-lorries) keyed strictly by lorryId so one lorry's GPS
     * never bleeds onto another lorry, and stopped/ready vehicles never show live GPS.
     */
    fun mergeFleetVehicles(
        lorries: List<LorryCardUiState>,
        trackingList: List<LiveTrackingLorryUiState>,
        reverseGeocodedNames: Map<Long, String> = emptyMap(),
        isNetworkAvailable: Boolean = true,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): MergedDashboardFleetResult {
        val trackingByLorryId = trackingList.associateBy { it.lorryId }

        val runningList = mutableListOf<DashboardVehicleCardUiState>()
        val stoppedList = mutableListOf<DashboardVehicleCardUiState>()
        val readyList = mutableListOf<DashboardVehicleCardUiState>()

        for (lorry in lorries) {
            val category = classifyCategory(lorry)
            when (category) {
                DashboardVehicleCategory.RUNNING -> {
                    val tracking = trackingByLorryId[lorry.id]
                    runningList.add(
                        buildRunningCardState(
                            lorry = lorry,
                            tracking = tracking,
                            reverseGeocodedName = reverseGeocodedNames[lorry.id],
                            isNetworkAvailable = isNetworkAvailable,
                            nowEpochMillis = nowEpochMillis
                        )
                    )
                }

                DashboardVehicleCategory.STOPPED -> {
                    stoppedList.add(buildNonRunningCardState(lorry, DashboardVehicleCategory.STOPPED))
                }

                DashboardVehicleCategory.READY -> {
                    readyList.add(buildNonRunningCardState(lorry, DashboardVehicleCategory.READY))
                }
            }
        }

        val summary = FleetOverviewState(
            runningNow = runningList.size.toLong(),
            readyToStart = readyList.size.toLong(),
            notReady = stoppedList.size.toLong(),
            totalLorries = lorries.size.toLong()
        )

        return MergedDashboardFleetResult(
            summary = summary,
            runningVehicles = runningList,
            stoppedVehicles = stoppedList,
            readyVehicles = readyList
        )
    }

    private fun buildRunningCardState(
        lorry: LorryCardUiState,
        tracking: LiveTrackingLorryUiState?,
        reverseGeocodedName: String?,
        isNetworkAvailable: Boolean,
        nowEpochMillis: Long
    ): DashboardVehicleCardUiState {
        val resolvedDriverName = cleanDriverName(lorry.assignedDriverName)
            ?: cleanDriverName(tracking?.driverName)
        val resolvedDriverPhone = lorry.assignedDriverPhone?.takeIf { it.isNotBlank() }
            ?: tracking?.driverPhone?.takeIf { it.isNotBlank() }

        val origin = tracking?.originLocation?.takeIf { it.isNotBlank() }
            ?: lorry.activeTripOrigin?.takeIf { it.isNotBlank() }
        val destination = tracking?.destinationLocation?.takeIf { it.isNotBlank() }
            ?: lorry.activeTripDestination?.takeIf { it.isNotBlank() }

        val etaText = tracking?.estimatedDrivingTime
            ?.takeIf { it.isNotBlank() && it != "--" }
            ?.let { "ETA: $it" }
            ?: lorry.activeTripEtaFormatted.takeIf { it.isNotBlank() && it != "ETA unavailable" }

        val lat = tracking?.latitude
        val lon = tracking?.longitude
        val validCoords = if (
            tracking != null &&
            tracking.hasGpsFix &&
            lat != null &&
            lon != null &&
            !(abs(lat) < 0.0001 && abs(lon) < 0.0001)
        ) {
            lat to lon
        } else {
            null
        }

        val gpsState: GpsDisplayState
        val locationText: String
        val formattedTime: String?

        if (validCoords != null && tracking != null) {
            val (fixLat, fixLon) = validCoords
            val parsedInstant = parseInstantSafe(tracking.lastGpsUpdate)
            val ageSeconds = if (parsedInstant != null) {
                abs(nowEpochMillis - parsedInstant.toEpochMilli()) / 1000L
            } else {
                null
            }

            val isStaleByClock = ageSeconds != null && ageSeconds > LIVE_THRESHOLD_SECONDS
            val isStaleByBackend = tracking.gpsStatus == GpsStatus.STALE || !tracking.isLive

            gpsState = if (isStaleByClock || isStaleByBackend) {
                GpsDisplayState.STALE
            } else {
                GpsDisplayState.LIVE
            }

            val backendDesc = tracking.currentLocationDescription
                .takeIf {
                    it.isNotBlank() &&
                        !it.equals("Waiting for driver location", ignoreCase = true) &&
                        !it.startsWith("Lat:", ignoreCase = true)
                }

            locationText = reverseGeocodedName?.takeIf { it.isNotBlank() }
                ?: backendDesc
                ?: CityCoordinateResolver.formatCoordinatesFallback(fixLat, fixLon)

            formattedTime = formatGpsTimestamp(
                lastUpdateIso = tracking.lastGpsUpdate,
                gpsDisplayState = gpsState,
                nowEpochMillis = nowEpochMillis
            )
        } else {
            gpsState = if (!isNetworkAvailable) GpsDisplayState.UNAVAILABLE else GpsDisplayState.UPDATING
            locationText = if (!isNetworkAvailable) "Location unavailable" else "Updating location..."
            formattedTime = if (!isNetworkAvailable) "Network unavailable" else "Waiting for driver GPS"
        }

        return DashboardVehicleCardUiState(
            lorryId = lorry.id,
            registrationNumber = lorry.registrationNumber,
            makeModel = lorry.makeModel,
            capacityTons = lorry.capacityTons,
            operationalStatus = lorry.operationalStatus,
            category = DashboardVehicleCategory.RUNNING,
            driverName = resolvedDriverName,
            driverPhone = resolvedDriverPhone,
            activeTripId = lorry.activeTripId ?: tracking?.tripId?.takeIf { it > 0L },
            activeTripReference = lorry.activeTripReference ?: tracking?.tripReference?.takeIf { it.isNotBlank() },
            originLocation = origin,
            destinationLocation = destination,
            tripEtaFormatted = etaText,
            gpsDisplayState = gpsState,
            currentLocationText = locationText,
            lastGpsUpdateIso = tracking?.lastGpsUpdate,
            lastGpsUpdateFormatted = formattedTime,
            latitude = validCoords?.first,
            longitude = validCoords?.second,
            speedKmh = if (validCoords != null) tracking?.currentSpeedKmh else null,
            distanceTravelledKm = tracking?.distanceTravelledKm,
            remainingDistanceKm = tracking?.remainingDistanceKm,
            lastTripDateIso = lorry.lastTripDate,
            lastTripDateFormatted = formatHistoricalDate(lorry.lastTripDate),
            notes = lorry.notes
        )
    }

    private fun buildNonRunningCardState(
        lorry: LorryCardUiState,
        category: DashboardVehicleCategory
    ): DashboardVehicleCardUiState {
        // Strictly omit live GPS fields for STOPPED and READY vehicles
        return DashboardVehicleCardUiState(
            lorryId = lorry.id,
            registrationNumber = lorry.registrationNumber,
            makeModel = lorry.makeModel,
            capacityTons = lorry.capacityTons,
            operationalStatus = lorry.operationalStatus,
            category = category,
            driverName = cleanDriverName(lorry.assignedDriverName),
            driverPhone = lorry.assignedDriverPhone?.takeIf { it.isNotBlank() },
            gpsDisplayState = GpsDisplayState.UNAVAILABLE,
            currentLocationText = if (category == DashboardVehicleCategory.STOPPED) {
                "Live GPS paused"
            } else {
                "Available for dispatch"
            },
            lastGpsUpdateIso = null,
            lastGpsUpdateFormatted = null,
            latitude = null,
            longitude = null,
            speedKmh = null,
            lastTripDateIso = lorry.lastTripDate,
            lastTripDateFormatted = formatHistoricalDate(lorry.lastTripDate),
            notes = lorry.notes
        )
    }

    private fun cleanDriverName(name: String?): String? {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty() || trimmed.equals("null", ignoreCase = true)) return null
        if (trimmed.equals("Assigned Driver", ignoreCase = true)) return null
        return trimmed
    }

    fun formatGpsTimestamp(
        lastUpdateIso: String?,
        gpsDisplayState: GpsDisplayState,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): String {
        val parsed = parseInstantSafe(lastUpdateIso)
            ?: return if (gpsDisplayState == GpsDisplayState.STALE) "Last updated recently" else "Live GPS"

        val ageSeconds = abs(nowEpochMillis - parsed.toEpochMilli()) / 1000L
        val relative = formatRelativeAge(ageSeconds)
        val clockStr = TIME_ONLY_FMT.format(parsed)

        return if (gpsDisplayState == GpsDisplayState.STALE) {
            "Last updated $relative ($clockStr)"
        } else {
            "Updated $relative • $clockStr"
        }
    }

    fun formatHistoricalDate(isoString: String?): String? {
        val parsed = parseInstantSafe(isoString) ?: return null
        return DATE_TIME_FMT.format(parsed)
    }

    private fun formatRelativeAge(ageSeconds: Long): String {
        return when {
            ageSeconds < 15 -> "just now"
            ageSeconds < 60 -> "${ageSeconds}s ago"
            ageSeconds < 3600 -> "${ageSeconds / 60}m ago"
            ageSeconds < 86400 -> "${ageSeconds / 3600}h ago"
            else -> "${ageSeconds / 86400}d ago"
        }
    }

    private fun parseInstantSafe(iso: String?): Instant? {
        if (iso.isNullOrBlank() || iso.equals("null", ignoreCase = true)) return null
        return runCatching { Instant.parse(iso.trim()) }.getOrNull()
    }

    fun formatStoppedStatusLabel(operationalStatus: String): String {
        return when (operationalStatus.uppercase(Locale.ROOT)) {
            "MAINTENANCE" -> "In Maintenance"
            "LOADING" -> "Loading Cargo"
            "UNAVAILABLE" -> "Idle / Parked"
            else -> "Stopped"
        }
    }

    fun parseLorriesJsonArray(rawJson: String): List<LorryCardUiState> {
        val jsonArray = JSONArray(rawJson)
        val list = mutableListOf<LorryCardUiState>()
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            list.add(
                LorryCardUiState(
                    id = obj.optLong("id"),
                    registrationNumber = optSafeString(obj, "registrationNumber", "Vehicle"),
                    makeModel = optSafeString(obj, "makeModel", "Commercial Lorry"),
                    capacityTons = obj.optDouble("capacityTons", 0.0),
                    operationalStatus = optSafeString(obj, "operationalStatus", "AVAILABLE"),
                    running = obj.optBoolean("running", false),
                    assignedDriverId = if (obj.has("assignedDriverId") && !obj.isNull("assignedDriverId")) obj.optLong("assignedDriverId") else null,
                    assignedDriverName = optNullableString(obj, "assignedDriverName"),
                    assignedDriverPhone = optNullableString(obj, "assignedDriverPhone"),
                    activeTripId = if (obj.has("activeTripId") && !obj.isNull("activeTripId")) obj.optLong("activeTripId") else null,
                    activeTripReference = optNullableString(obj, "activeTripReference"),
                    activeTripOrigin = optNullableString(obj, "activeTripOrigin"),
                    activeTripDestination = optNullableString(obj, "activeTripDestination"),
                    activeTripStartTime = optNullableString(obj, "activeTripStartTime"),
                    activeTripEtaFormatted = optSafeString(obj, "activeTripEtaFormatted", "ETA unavailable"),
                    totalTrips = obj.optLong("totalTrips", 0L),
                    completedTrips = obj.optLong("completedTrips", 0L),
                    inProgressTrips = obj.optLong("inProgressTrips", 0L),
                    cancelledTrips = obj.optLong("cancelledTrips", 0L),
                    totalRecordedDistanceKm = obj.optDouble("totalRecordedDistanceKm", 0.0),
                    totalMaintenanceCost = obj.optDouble("totalMaintenanceCost", 0.0),
                    notes = optNullableString(obj, "notes"),
                    lastTripDate = optNullableString(obj, "lastTripDate")
                )
            )
        }
        return list
    }

    fun parseTrackingJsonArray(rawJson: String): List<LiveTrackingLorryUiState> {
        val array = JSONArray(rawJson)
        val list = mutableListOf<LiveTrackingLorryUiState>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            list.add(
                LiveTrackingLorryUiState(
                    lorryId = obj.optLong("lorryId"),
                    registrationNumber = optSafeString(obj, "registrationNumber", ""),
                    makeModel = optSafeString(obj, "makeModel", ""),
                    tripId = obj.optLong("tripId"),
                    tripReference = optSafeString(obj, "tripReference", ""),
                    driverName = optSafeString(obj, "driverName", ""),
                    driverPhone = optNullableString(obj, "driverPhone"),
                    originLocation = optSafeString(obj, "originLocation", ""),
                    destinationLocation = optSafeString(obj, "destinationLocation", ""),
                    currentLocationDescription = optSafeString(obj, "currentLocationDescription", "Waiting for driver location"),
                    latitude = if (obj.has("latitude") && !obj.isNull("latitude")) obj.getDouble("latitude") else null,
                    longitude = if (obj.has("longitude") && !obj.isNull("longitude")) obj.getDouble("longitude") else null,
                    currentSpeedKmh = if (obj.has("currentSpeedKmh") && !obj.isNull("currentSpeedKmh")) obj.getDouble("currentSpeedKmh") else null,
                    heading = if (obj.has("heading") && !obj.isNull("heading")) obj.getDouble("heading") else null,
                    accuracyMeters = if (obj.has("accuracyMeters") && !obj.isNull("accuracyMeters")) obj.getDouble("accuracyMeters") else null,
                    distanceTravelledKm = obj.optDouble("distanceTravelledKm", 0.0),
                    remainingDistanceKm = obj.optDouble("remainingDistanceKm", 0.0),
                    estimatedDrivingTime = optSafeString(obj, "estimatedDrivingTime", "--"),
                    estimatedArrival = optSafeString(obj, "estimatedArrival", "--"),
                    gpsStatus = TrackingFormattingHelper.parseGpsStatus(optNullableString(obj, "gpsStatus")),
                    lastGpsUpdate = optNullableString(obj, "lastGpsUpdate"),
                    isLive = obj.optBoolean("isLive", false),
                    hasGpsFix = obj.optBoolean("hasGpsFix", false)
                )
            )
        }
        return list
    }

    private fun optSafeString(obj: JSONObject, key: String, default: String): String {
        if (!obj.has(key) || obj.isNull(key)) return default
        val value = obj.optString(key, default)
        return if (value.isBlank() || value.equals("null", ignoreCase = true)) default else value
    }

    private fun optNullableString(obj: JSONObject, key: String): String? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val value = obj.optString(key, "")
        return if (value.isBlank() || value.equals("null", ignoreCase = true)) null else value
    }
}
