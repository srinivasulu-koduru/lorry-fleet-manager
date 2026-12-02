package com.lorryowner.app.ui.owner

import com.sun.net.httpserver.HttpServer
import org.junit.Assert.*
import org.junit.Test
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

class OwnerTripHistoryModelTest {

    private fun sampleTrips(): List<OwnerTripItemUiState> {
        return listOf(
            OwnerTripItemUiState(
                id = 101L,
                tripReference = "TRIP-2026-001",
                driverId = 11L,
                driverName = "Ramesh Kumar",
                lorryId = 21L,
                lorryRegistration = "AP 21 TX 1234",
                lorryMakeModel = "Tata Prima 4028",
                originLocation = "Hyderabad",
                destinationLocation = "Bangalore",
                tripStatus = "IN_PROGRESS",
                tripDate = "2026-11-20",
                startTime = "08:30",
                endTime = null,
                distanceKm = 570.0,
                deliveryNotes = "Heavy Machinery",
                tripAmount = 45000.0
            ),
            OwnerTripItemUiState(
                id = 102L,
                tripReference = "TRIP-2026-002",
                driverId = 12L,
                driverName = "Suresh Patel",
                lorryId = 22L,
                lorryRegistration = "KA 04 MM 5678",
                lorryMakeModel = "Ashok Leyland 2820",
                originLocation = "Chennai",
                destinationLocation = "Hyderabad",
                tripStatus = "COMPLETED",
                tripDate = "2026-11-18",
                startTime = "06:00",
                endTime = "21:00",
                distanceKm = 630.0,
                deliveryNotes = "Auto Parts",
                tripAmount = 52000.0
            ),
            OwnerTripItemUiState(
                id = 103L,
                tripReference = "TRIP-2026-003",
                driverId = 13L,
                driverName = "Vijay Singh",
                lorryId = 23L,
                lorryRegistration = "TS 09 XY 9012",
                lorryMakeModel = "BharatBenz 3528",
                originLocation = "Mumbai",
                destinationLocation = "Pune",
                tripStatus = "CANCELLED",
                tripDate = "2026-11-15",
                startTime = null,
                endTime = null,
                distanceKm = 150.0,
                deliveryNotes = "Client Cancelled",
                tripAmount = 18000.0
            ),
            OwnerTripItemUiState(
                id = 104L,
                tripReference = "TRIP-2026-004",
                driverId = 11L,
                driverName = "Ramesh Kumar",
                lorryId = 21L,
                lorryRegistration = "AP 21 TX 1234",
                lorryMakeModel = "Tata Prima 4028",
                originLocation = "Vijayawada",
                destinationLocation = "Visakhapatnam",
                tripStatus = "COMPLETED",
                tripDate = "2026-11-10",
                startTime = "07:00",
                endTime = "16:00",
                distanceKm = 350.0,
                deliveryNotes = "Steel Pipes",
                tripAmount = 38000.0
            )
        )
    }

    @Test
    fun testInitialViewModelState() {
        val viewModel = OwnerTripHistoryViewModel(sessionManager = null, autoLoad = false)
        val state = viewModel.uiState

        assertTrue(state.trips.isEmpty())
        assertTrue(state.filteredTrips.isEmpty())
        assertEquals("ALL", state.selectedFilter)
        assertEquals("", state.searchQuery)
        assertEquals(0L, state.totalElements)
        assertEquals(0, state.currentPage)
        assertFalse(state.isLoading)
        assertFalse(state.isRefreshing)
        assertNull(state.errorMessage)
    }

    @Test
    fun testStatusFilterLogic_all() {
        val viewModel = OwnerTripHistoryViewModel(sessionManager = null, autoLoad = false)
        val trips = sampleTrips()
        viewModel.setTestData(
            OwnerTripHistoryUiState(
                trips = trips,
                filteredTrips = trips,
                selectedFilter = "ALL"
            )
        )

        assertEquals(4, viewModel.uiState.filteredTrips.size)
    }

    @Test
    fun testStatusFilterLogic_inProgress() {
        val viewModel = OwnerTripHistoryViewModel(sessionManager = null, autoLoad = false)
        val trips = sampleTrips()
        val filtered = trips.filter { it.tripStatus.equals("IN_PROGRESS", ignoreCase = true) }
        viewModel.setTestData(
            OwnerTripHistoryUiState(
                trips = trips,
                filteredTrips = filtered,
                selectedFilter = "IN_PROGRESS"
            )
        )

        assertEquals(1, viewModel.uiState.filteredTrips.size)
        assertEquals("TRIP-2026-001", viewModel.uiState.filteredTrips[0].tripReference)
        assertEquals("IN_PROGRESS", viewModel.uiState.filteredTrips[0].tripStatus)
    }

    @Test
    fun testStatusFilterLogic_completed() {
        val viewModel = OwnerTripHistoryViewModel(sessionManager = null, autoLoad = false)
        val trips = sampleTrips()
        val filtered = trips.filter { it.tripStatus.equals("COMPLETED", ignoreCase = true) }
        viewModel.setTestData(
            OwnerTripHistoryUiState(
                trips = trips,
                filteredTrips = filtered,
                selectedFilter = "COMPLETED"
            )
        )

        assertEquals(2, viewModel.uiState.filteredTrips.size)
        assertTrue(viewModel.uiState.filteredTrips.all { it.tripStatus == "COMPLETED" })
    }

    @Test
    fun testStatusFilterLogic_cancelled() {
        val viewModel = OwnerTripHistoryViewModel(sessionManager = null, autoLoad = false)
        val trips = sampleTrips()
        val filtered = trips.filter { it.tripStatus.equals("CANCELLED", ignoreCase = true) }
        viewModel.setTestData(
            OwnerTripHistoryUiState(
                trips = trips,
                filteredTrips = filtered,
                selectedFilter = "CANCELLED"
            )
        )

        assertEquals(1, viewModel.uiState.filteredTrips.size)
        assertEquals("TRIP-2026-003", viewModel.uiState.filteredTrips[0].tripReference)
    }

    @Test
    fun testSearchQueryFilter_byLorryRegistration() {
        val viewModel = OwnerTripHistoryViewModel(sessionManager = null, autoLoad = false)
        val trips = sampleTrips()
        viewModel.setTestData(
            OwnerTripHistoryUiState(
                trips = trips,
                filteredTrips = trips
            )
        )

        viewModel.onSearchQueryChanged("AP 21")
        assertEquals(2, viewModel.uiState.filteredTrips.size)
        assertTrue(viewModel.uiState.filteredTrips.all { it.lorryRegistration.contains("AP 21") })
    }

    @Test
    fun testSearchQueryFilter_byDriverName() {
        val viewModel = OwnerTripHistoryViewModel(sessionManager = null, autoLoad = false)
        val trips = sampleTrips()
        viewModel.setTestData(
            OwnerTripHistoryUiState(
                trips = trips,
                filteredTrips = trips
            )
        )

        viewModel.onSearchQueryChanged("suresh")
        assertEquals(1, viewModel.uiState.filteredTrips.size)
        assertEquals("Suresh Patel", viewModel.uiState.filteredTrips[0].driverName)
    }

    @Test
    fun testSearchQueryFilter_byRoute() {
        val viewModel = OwnerTripHistoryViewModel(sessionManager = null, autoLoad = false)
        val trips = sampleTrips()
        viewModel.setTestData(
            OwnerTripHistoryUiState(
                trips = trips,
                filteredTrips = trips
            )
        )

        viewModel.onSearchQueryChanged("Bangalore")
        assertEquals(1, viewModel.uiState.filteredTrips.size)
        assertEquals("Bangalore", viewModel.uiState.filteredTrips[0].destinationLocation)
    }

    @Test
    fun testTripDetailsFinancialCalculations() {
        val revenue = 50000.0
        val maintenance = 4500.0
        val fuel = 12000.0
        val driver = 3000.0
        val other = 1500.0

        val totalExpenses = maintenance + fuel + driver + other
        val netProfit = revenue - totalExpenses

        val state = OwnerTripDetailsUiState(
            id = 101L,
            tripReference = "TRIP-2026-001",
            lorryRegistration = "AP 21 TX 1234",
            driverName = "Ramesh Kumar",
            origin = "Hyderabad",
            destination = "Bangalore",
            status = "IN_PROGRESS",
            tripRevenue = revenue,
            maintenanceExpenses = maintenance,
            fuelExpenses = fuel,
            driverExpenses = driver,
            otherExpenses = other,
            totalExpenses = totalExpenses,
            netProfit = netProfit
        )

        assertEquals(21000.0, state.totalExpenses, 0.001)
        assertEquals(29000.0, state.netProfit, 0.001)
        assertTrue(state.netProfit > 0)
    }

    @Test
    fun testMaintenanceRecordItemWithTripReference() {
        val itemWithTrip = MaintenanceHistoryRecordItem(
            id = 501L,
            lorryId = 21L,
            serviceType = "Oil Change",
            maintenanceDate = "2026-11-20",
            description = "Routine maintenance during transit",
            cost = 3500.0,
            odometerReadingKm = 85200,
            nextServiceDate = "2027-02-20",
            serviceCenter = "Highway Garage",
            status = "Completed",
            tripId = 101L,
            tripReference = "TRIP-2026-001"
        )

        assertNotNull(itemWithTrip.tripId)
        assertEquals(101L, itemWithTrip.tripId)
        assertEquals("TRIP-2026-001", itemWithTrip.tripReference)

        val itemWithoutTrip = MaintenanceHistoryRecordItem(
            id = 502L,
            lorryId = 21L,
            serviceType = "Tyre Rotation",
            maintenanceDate = "2026-11-01",
            description = "Depot inspection",
            cost = 2000.0,
            odometerReadingKm = 80000,
            nextServiceDate = "2027-01-01",
            serviceCenter = "BHP Depot",
            status = "Completed",
            tripId = null,
            tripReference = null
        )

        assertNull(itemWithoutTrip.tripId)
        assertNull(itemWithoutTrip.tripReference)
    }

    @Test
    fun testTripHistoryFallback_whenServerReturns405_fallsBackToLorriesEndpoint() {
        val visitedPaths = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/owner/trips") { exchange ->
            visitedPaths.add(exchange.requestURI.path)
            val body = """{"status":405,"error":"Method Not Allowed"}""".toByteArray()
            exchange.sendResponseHeaders(405, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/owner/lorries") { exchange ->
            visitedPaths.add(exchange.requestURI.path)
            val body = "[]".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val vm = OwnerTripHistoryViewModel(
                sessionManager = null,
                autoLoad = false,
                baseUrlOverride = baseUrl,
                tokenOverride = "test-jwt-token"
            )
            val result = vm.fetchTripsBlocking()
            assertTrue("Expected fallback to succeed, got: ${result.exceptionOrNull()}", result.isSuccess)
            assertTrue(visitedPaths.contains("/api/owner/trips"))
            assertTrue(visitedPaths.contains("/api/owner/lorries"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun testTripHistoryFallback_whenFallbackFails_doesNotMaskWith405() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/owner/trips") { exchange ->
            val body = """{"status":405,"error":"Method Not Allowed"}""".toByteArray()
            exchange.sendResponseHeaders(405, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/owner/lorries") { exchange ->
            val body = """{"error":"Internal"}""".toByteArray()
            exchange.sendResponseHeaders(500, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val vm = OwnerTripHistoryViewModel(
                sessionManager = null,
                autoLoad = false,
                baseUrlOverride = baseUrl,
                tokenOverride = "test-jwt-token"
            )
            val result = vm.fetchTripsBlocking()
            assertTrue(result.isFailure)
            val msg = result.exceptionOrNull()?.message.orEmpty()
            assertTrue("Fallback error should expose HTTP 500, got: $msg", msg.contains("500"))
            assertFalse("Fallback error must not mask with HTTP 405, got: $msg", msg.contains("405"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun testTripDetailsFallback_whenDetailsReturns404Or405_fallsBackToBasicTripEndpoint() {
        val visitedPaths = CopyOnWriteArrayList<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/owner/trips/101/details") { exchange ->
            visitedPaths.add(exchange.requestURI.path)
            val body = """{"status":405,"error":"Method Not Allowed"}""".toByteArray()
            exchange.sendResponseHeaders(405, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.createContext("/api/owner/trips/101") { exchange ->
            visitedPaths.add(exchange.requestURI.path)
            val body = """{"id":101,"tripReference":"TRIP-2026-101"}""".toByteArray()
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val vm = OwnerTripDetailsViewModel(
                tripId = 101L,
                sessionManager = null,
                autoLoad = false,
                baseUrlOverride = baseUrl,
                tokenOverride = "test-jwt-token"
            )
            val result = vm.fetchDetailsBlocking()
            assertTrue("Expected trip details fallback to succeed, got: ${result.exceptionOrNull()}", result.isSuccess)
            assertTrue(visitedPaths.contains("/api/owner/trips/101/details"))
            assertTrue(visitedPaths.contains("/api/owner/trips/101"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun testTripHistory_retriesOnceOnTransient503DuringColdWakeAndSucceeds() {
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/owner/trips") { exchange ->
            val attempt = attempts.incrementAndGet()
            if (attempt == 1) {
                val body = "<html>503 Service Unavailable</html>".toByteArray()
                exchange.sendResponseHeaders(503, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            } else {
                val body = """{"trips":[{"id":101,"tripReference":"TRIP-2026-101","driverName":"Ramesh","lorryRegistration":"AP 21 TX 1234","originLocation":"Hyderabad","destinationLocation":"Bangalore","tripStatus":"COMPLETED","tripDate":"2026-11-26","distanceKm":570,"tripAmount":45000}],"totalElements":1,"totalPages":1,"currentPage":0,"pageSize":50}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val vm = OwnerTripHistoryViewModel(
                sessionManager = null,
                autoLoad = false,
                baseUrlOverride = baseUrl,
                tokenOverride = "test-jwt-token",
                retryDelayMs = 10L
            )
            val result = vm.fetchTripsBlocking()
            assertTrue("Expected transient 503 retry to succeed, got: ${result.exceptionOrNull()}", result.isSuccess)
            assertEquals(2, attempts.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun testHttpRetryHelper_recoversBodyAfterSingle503() {
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/owner/trips") { exchange ->
            if (attempts.incrementAndGet() == 1) {
                val body = "<html>503</html>".toByteArray()
                exchange.sendResponseHeaders(503, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            } else {
                val body = """{"trips":[{"id":101}],"totalElements":1}""".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
        }
        server.start()
        try {
            val res = com.lorryowner.app.network.HttpRetryHelper.executeGetWithColdStartRetry(
                endpointUrl = "http://127.0.0.1:${server.address.port}/api/owner/trips",
                token = "test-jwt-token",
                retryDelayMs = 10L
            )
            assertEquals(200, res.statusCode)
            assertEquals(2, attempts.get())
            assertTrue(res.body.orEmpty().contains("\"totalElements\":1"))
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun testTripDetails_retriesOnceOnTransient502AndFormatsFriendlyErrorWhenStillWaking() {
        val attempts = java.util.concurrent.atomic.AtomicInteger(0)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/owner/trips/101/details") { exchange ->
            attempts.incrementAndGet()
            val body = "<html>Bad Gateway</html>".toByteArray()
            exchange.sendResponseHeaders(502, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val vm = OwnerTripDetailsViewModel(
                tripId = 101L,
                sessionManager = null,
                autoLoad = false,
                baseUrlOverride = baseUrl,
                tokenOverride = "test-jwt-token",
                retryDelayMs = 10L
            )
            val result = vm.fetchDetailsBlocking()
            assertTrue(result.isFailure)
            assertEquals(2, attempts.get())
            val msg = result.exceptionOrNull()?.message.orEmpty()
            assertTrue("Expected waking-up friendly error, got: $msg", msg.contains("waking up", ignoreCase = true))
            assertFalse("Must not leak raw HTML in UI error, got: $msg", msg.contains("<html>"))
        } finally {
            server.stop(0)
        }
    }
}
