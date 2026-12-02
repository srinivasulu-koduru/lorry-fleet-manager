package com.lorryowner.app.ui.owner

import com.lorryowner.app.network.CityCoordinateResolver
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class OwnerDashboardRedesignTest {

    private fun makeLorry(
        id: Long,
        reg: String,
        status: String,
        running: Boolean = false,
        driverName: String? = null,
        driverPhone: String? = null,
        tripId: Long? = null,
        origin: String? = null,
        dest: String? = null,
        lastTripDate: String? = null
    ): LorryCardUiState {
        return LorryCardUiState(
            id = id,
            registrationNumber = reg,
            makeModel = "Tata Prima 4028",
            capacityTons = 28.0,
            operationalStatus = status,
            running = running,
            assignedDriverId = if (driverName != null) id + 100 else null,
            assignedDriverName = driverName,
            assignedDriverPhone = driverPhone,
            activeTripId = tripId,
            activeTripReference = tripId?.let { "TRIP-2026-0$it" },
            activeTripOrigin = origin,
            activeTripDestination = dest,
            lastTripDate = lastTripDate
        )
    }

    private fun makeTracking(
        lorryId: Long,
        reg: String,
        tripId: Long,
        driverName: String,
        origin: String,
        dest: String,
        lat: Double?,
        lon: Double?,
        lastGpsUpdateIso: String?,
        gpsStatus: GpsStatus,
        isLive: Boolean,
        hasGpsFix: Boolean,
        locationDesc: String = "Near Kurnool (NH 44)",
        speedKmh: Double? = 52.0
    ): LiveTrackingLorryUiState {
        return LiveTrackingLorryUiState(
            lorryId = lorryId,
            registrationNumber = reg,
            makeModel = "Tata Prima 4028",
            tripId = tripId,
            tripReference = "TRIP-2026-0$tripId",
            driverName = driverName,
            originLocation = origin,
            destinationLocation = dest,
            currentLocationDescription = locationDesc,
            latitude = lat,
            longitude = lon,
            currentSpeedKmh = speedKmh,
            distanceTravelledKm = 180.0,
            remainingDistanceKm = 120.0,
            estimatedDrivingTime = "2h 20m",
            gpsStatus = gpsStatus,
            lastGpsUpdate = lastGpsUpdateIso,
            isLive = isLive,
            hasGpsFix = hasGpsFix
        )
    }

    @Test
    fun test1_fourRunningTwoStoppedThreeReadyPartitionAndCounts() {
        val nowMs = Instant.parse("2026-12-02T12:00:00Z").toEpochMilli()
        val recentIso = "2026-12-02T11:59:40Z"

        val lorries = listOf(
            makeLorry(1L, "AP 37 BJ 1234", "ON_TRIP", running = true, driverName = "Karan S.", tripId = 10L, origin = "Nellore", dest = "Vizag"),
            makeLorry(2L, "KA 01 MN 7890", "ON_TRIP", running = true, driverName = "Ramesh K.", tripId = 11L, origin = "Bangalore", dest = "Hyderabad"),
            makeLorry(3L, "AP 16 CK 4321", "ON_TRIP", running = true, driverName = "Suresh P.", tripId = 12L, origin = "Vijayawada", dest = "Chennai"),
            makeLorry(4L, "TS 34 KL 9012", "ON_TRIP", running = true, driverName = "Mahesh R.", tripId = 13L, origin = "Hyderabad", dest = "Pune"),
            makeLorry(5L, "TS 09 FU 5678", "MAINTENANCE", running = false, driverName = "Ravi K.", lastTripDate = "2026-12-01T10:00:00Z"),
            makeLorry(6L, "KA 19 PQ 1357", "LOADING", running = false, driverName = null),
            makeLorry(7L, "MH 12 XY 2468", "AVAILABLE", running = false, driverName = "Vijay T."),
            makeLorry(8L, "AP 39 HT 5678", "AVAILABLE", running = false, driverName = null),
            makeLorry(9L, "TN 11 AB 8765", "AVAILABLE", running = false, driverName = "Arjun B.")
        )

        val tracking = listOf(
            makeTracking(1L, "AP 37 BJ 1234", 10L, "Karan S.", "Nellore", "Vizag", 15.5057, 80.0499, recentIso, GpsStatus.LIVE, true, true),
            makeTracking(2L, "KA 01 MN 7890", 11L, "Ramesh K.", "Bangalore", "Hyderabad", 14.6819, 77.6006, recentIso, GpsStatus.LIVE, true, true),
            makeTracking(3L, "AP 16 CK 4321", 12L, "Suresh P.", "Vijayawada", "Chennai", 14.4426, 79.9865, recentIso, GpsStatus.LIVE, true, true),
            makeTracking(4L, "TS 34 KL 9012", 13L, "Mahesh R.", "Hyderabad", "Pune", 17.6599, 75.9064, recentIso, GpsStatus.LIVE, true, true)
        )

        val vm = OwnerDashboardViewModel(sessionManager = null, appContext = null, autoLoad = false, nowProvider = { nowMs })
        vm.applyFleetSnapshotForTesting(
            lorries = lorries,
            trackingList = tracking,
            reverseGeocodedNames = mapOf(
                1L to "Ongole, Andhra Pradesh",
                2L to "Anantapur, Andhra Pradesh",
                3L to "Nellore, Andhra Pradesh",
                4L to "Solapur, Maharashtra"
            ),
            nowEpochMillis = nowMs
        )

        val state = vm.uiState
        assertEquals(9L, state.fleetOverview.totalLorries)
        assertEquals(4L, state.fleetOverview.runningNow)
        assertEquals(2L, state.fleetOverview.notReady)
        assertEquals(3L, state.fleetOverview.readyToStart)

        assertEquals(4, state.runningVehicles.size)
        assertEquals(2, state.stoppedVehicles.size)
        assertEquals(3, state.readyVehicles.size)

        assertEquals("Ongole, Andhra Pradesh", state.runningVehicles[0].currentLocationText)
        assertEquals("Solapur, Maharashtra", state.runningVehicles[3].currentLocationText)
    }

    @Test
    fun test2_dynamicGpsUpdatesOnlyMatchingLorryAndDetectsStaleOrUnavailableGps() {
        val nowMs = Instant.parse("2026-12-02T12:10:00Z").toEpochMilli()
        val liveIso = "2026-12-02T12:09:40Z" // 20s ago -> LIVE
        val staleIso = "2026-12-02T11:55:00Z" // 15m ago -> STALE (> 90s)

        val lorries = listOf(
            makeLorry(1L, "AP 37 BJ 1234", "ON_TRIP", running = true, driverName = "Karan S.", tripId = 10L, origin = "Nellore", dest = "Vizag"),
            makeLorry(2L, "KA 01 MN 7890", "ON_TRIP", running = true, driverName = "Ramesh K.", tripId = 11L, origin = "Bangalore", dest = "Hyderabad")
        )

        val initialTracking = listOf(
            makeTracking(1L, "AP 37 BJ 1234", 10L, "Karan S.", "Nellore", "Vizag", 14.4426, 79.9865, liveIso, GpsStatus.LIVE, true, true),
            makeTracking(2L, "KA 01 MN 7890", 11L, "Ramesh K.", "Bangalore", "Hyderabad", 14.6819, 77.6006, liveIso, GpsStatus.LIVE, true, true)
        )

        val vm = OwnerDashboardViewModel(sessionManager = null, appContext = null, autoLoad = false, nowProvider = { nowMs })
        vm.applyFleetSnapshotForTesting(
            lorries = lorries,
            trackingList = initialTracking,
            reverseGeocodedNames = mapOf(1L to "Nellore, AP", 2L to "Anantapur, AP"),
            nowEpochMillis = nowMs
        )

        // Update only lorry 2 GPS + turn lorry 1 GPS stale
        val updatedTracking = listOf(
            makeTracking(1L, "AP 37 BJ 1234", 10L, "Karan S.", "Nellore", "Vizag", 14.4426, 79.9865, staleIso, GpsStatus.STALE, false, true),
            makeTracking(2L, "KA 01 MN 7890", 11L, "Ramesh K.", "Bangalore", "Hyderabad", 15.8281, 78.0373, liveIso, GpsStatus.LIVE, true, true, speedKmh = 64.0)
        )
        vm.applyFleetSnapshotForTesting(
            lorries = lorries,
            trackingList = updatedTracking,
            reverseGeocodedNames = mapOf(1L to "Nellore, AP", 2L to "Kurnool, AP"),
            nowEpochMillis = nowMs
        )

        val card1 = vm.uiState.runningVehicles.first { it.lorryId == 1L }
        val card2 = vm.uiState.runningVehicles.first { it.lorryId == 2L }

        assertEquals(GpsDisplayState.STALE, card1.gpsDisplayState)
        assertTrue(card1.lastGpsUpdateFormatted.orEmpty().startsWith("Last updated"))
        assertEquals(14.4426, card1.latitude!!, 0.0001)

        assertEquals(GpsDisplayState.LIVE, card2.gpsDisplayState)
        assertEquals("Kurnool, AP", card2.currentLocationText)
        assertEquals(15.8281, card2.latitude!!, 0.0001)
        assertEquals(64.0, card2.speedKmh!!, 0.01)

        // Missing GPS offline vs online
        val noFixTracking = listOf(
            makeTracking(1L, "AP 37 BJ 1234", 10L, "Karan S.", "Nellore", "Vizag", null, null, null, GpsStatus.WAITING_FOR_LOCATION, false, false)
        )
        vm.applyFleetSnapshotForTesting(lorries = listOf(lorries[0]), trackingList = noFixTracking, isNetworkAvailable = false, nowEpochMillis = nowMs)
        assertEquals(GpsDisplayState.UNAVAILABLE, vm.uiState.runningVehicles[0].gpsDisplayState)
        assertEquals("Location unavailable", vm.uiState.runningVehicles[0].currentLocationText)

        vm.applyFleetSnapshotForTesting(lorries = listOf(lorries[0]), trackingList = noFixTracking, isNetworkAvailable = true, nowEpochMillis = nowMs)
        assertEquals(GpsDisplayState.UPDATING, vm.uiState.runningVehicles[0].gpsDisplayState)
        assertEquals("Updating location...", vm.uiState.runningVehicles[0].currentLocationText)
    }

    @Test
    fun test3And4_driverReassignmentAndTripCompletionUpdateSections() {
        val nowMs = Instant.parse("2026-12-02T12:15:00Z").toEpochMilli()
        val vm = OwnerDashboardViewModel(sessionManager = null, appContext = null, autoLoad = false, nowProvider = { nowMs })

        val initialLorry = makeLorry(1L, "AP 37 BJ 1234", "ON_TRIP", running = true, driverName = "Ramesh", tripId = 10L, origin = "Nellore", dest = "Vizag")
        val unassignedReady = makeLorry(2L, "AP 39 HT 5678", "AVAILABLE", running = false, driverName = null)

        vm.applyFleetSnapshotForTesting(
            lorries = listOf(initialLorry, unassignedReady),
            trackingList = listOf(makeTracking(1L, "AP 37 BJ 1234", 10L, "Ramesh", "Nellore", "Vizag", 15.5, 80.0, "2026-12-02T12:14:40Z", GpsStatus.LIVE, true, true)),
            nowEpochMillis = nowMs
        )

        assertEquals("Ramesh", vm.uiState.runningVehicles[0].driverName)
        assertNull(vm.uiState.readyVehicles[0].driverName)

        // Driver reassigned on running lorry
        val reassignedLorry = initialLorry.copy(assignedDriverName = "Mahesh Babu")
        vm.applyFleetSnapshotForTesting(
            lorries = listOf(reassignedLorry, unassignedReady),
            trackingList = listOf(makeTracking(1L, "AP 37 BJ 1234", 10L, "Mahesh Babu", "Nellore", "Vizag", 15.6, 80.1, "2026-12-02T12:14:50Z", GpsStatus.LIVE, true, true)),
            nowEpochMillis = nowMs
        )
        assertEquals("Mahesh Babu", vm.uiState.runningVehicles[0].driverName)

        // Trip completed -> backend moves lorry operationalStatus to AVAILABLE & running = false
        val completedLorry = reassignedLorry.copy(
            operationalStatus = "AVAILABLE",
            running = false,
            activeTripId = null,
            activeTripOrigin = null,
            activeTripDestination = null,
            lastTripDate = "2026-12-02T12:15:00Z"
        )
        vm.applyFleetSnapshotForTesting(
            lorries = listOf(completedLorry, unassignedReady),
            trackingList = emptyList(),
            nowEpochMillis = nowMs
        )

        assertTrue(vm.uiState.runningVehicles.isEmpty())
        assertEquals(2, vm.uiState.readyVehicles.size)
        assertEquals(0L, vm.uiState.fleetOverview.runningNow)
        assertEquals(2L, vm.uiState.fleetOverview.readyToStart)
        assertNull(vm.uiState.readyVehicles[0].latitude)
        assertNull(vm.uiState.readyVehicles[0].longitude)
    }

    @Test
    fun test5And7_stoppedVehiclesNeverShowLiveGpsAndApiErrorHasNoFakeData() {
        val nowMs = Instant.parse("2026-12-02T12:20:00Z").toEpochMilli()
        val vm = OwnerDashboardViewModel(sessionManager = null, appContext = null, autoLoad = false, nowProvider = { nowMs })

        val stoppedMaintenance = makeLorry(5L, "TS 09 FU 5678", "MAINTENANCE", running = false, driverName = "Ravi K.", lastTripDate = "2026-12-01T14:30:00Z")
        val stoppedLoading = makeLorry(6L, "KA 19 PQ 1357", "LOADING", running = false, driverName = null)

        // Even if stale tracking array contains an entry for ID 5, stopped lorry must NEVER attach live GPS
        val strayTracking = listOf(
            makeTracking(5L, "TS 09 FU 5678", 99L, "Ravi K.", "A", "B", 17.385, 78.486, "2026-12-02T12:19:50Z", GpsStatus.LIVE, true, true)
        )

        vm.applyFleetSnapshotForTesting(
            lorries = listOf(stoppedMaintenance, stoppedLoading),
            trackingList = strayTracking,
            nowEpochMillis = nowMs
        )

        assertTrue(vm.uiState.runningVehicles.isEmpty())
        assertEquals(2, vm.uiState.stoppedVehicles.size)
        for (stopped in vm.uiState.stoppedVehicles) {
            assertEquals(GpsDisplayState.UNAVAILABLE, stopped.gpsDisplayState)
            assertNull(stopped.latitude)
            assertNull(stopped.longitude)
            assertNull(stopped.speedKmh)
            assertEquals("Live GPS paused", stopped.currentLocationText)
        }
        assertNotNull(vm.uiState.stoppedVehicles[0].lastTripDateFormatted)

        // API error must never inject fake lorries
        vm.applyFleetErrorForTesting("HTTP 500: Server error")
        assertEquals("HTTP 500: Server error", vm.uiState.fleetErrorMessage)
        assertTrue(vm.uiState.runningVehicles.isEmpty())
        assertTrue(vm.uiState.stoppedVehicles.isEmpty())
        assertTrue(vm.uiState.readyVehicles.isEmpty())
    }

    @Test
    fun testReverseGeocoderAddressFormattingAndCacheKey() {
        assertEquals("Tadipatri, Andhra Pradesh", CityCoordinateResolver.formatAddressText(null, null, "Tadipatri", "Anantapur", "Andhra Pradesh", null))
        assertEquals("Auto Nagar, Vijayawada", CityCoordinateResolver.formatAddressText("Auto Nagar", "NH 16", "Vijayawada", "Krishna", "Andhra Pradesh", null))
        assertEquals("14912,78013", CityCoordinateResolver.coordinateCacheKey(14.9123, 78.0126))
        assertEquals("14.9123°N, 78.0125°E", CityCoordinateResolver.formatCoordinatesFallback(14.9123, 78.0125))
    }
}
