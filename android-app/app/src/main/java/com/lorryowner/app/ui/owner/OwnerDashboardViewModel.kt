package com.lorryowner.app.ui.owner

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lorryowner.app.network.ApiConfig
import com.lorryowner.app.network.CityCoordinateResolver
import com.lorryowner.app.network.HttpRetryHelper
import com.lorryowner.app.security.SessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.text.NumberFormat
import java.time.LocalTime
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class FleetOverviewState(
    val runningNow: Long = 0,
    val readyToStart: Long = 0,
    val notReady: Long = 0,
    val totalLorries: Long = 0
)

data class FinancialSummaryState(
    val monthLabel: String = "This month",
    val isSample: Boolean = false,
    val totalTrips: String = "0",
    val totalTripsTrend: String = "—",
    val income: String = "₹0",
    val incomeTrend: String = "—",
    val expenses: String = "₹0",
    val expensesTrend: String = "—",
    val profit: String = "₹0",
    val profitTrend: String = "—"
)

data class ActivityItemState(
    val id: Long,
    val registrationNumber: String,
    val statusDescription: String,
    val timeAgo: String,
    val colorIndicator: String // "GREEN", "ORANGE", "BLUE"
)

data class LorryItemState(
    val id: Long,
    val registrationNumber: String,
    val makeModel: String,
    val capacityTons: Double,
    val operationalStatus: String,
    val notes: String
)

data class OwnerDashboardUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isFleetLoading: Boolean = false,
    val errorMessage: String? = null,
    val fleetErrorMessage: String? = null,
    val hasLoadedFleetOnce: Boolean = false,
    val isSessionExpired: Boolean = false,
    val isOffline: Boolean = false,
    val ownerName: String = "Owner",
    val greeting: String = GreetingHelper.getGreeting(),
    val unreadNotificationsCount: Int = 1,
    val fleetOverview: FleetOverviewState = FleetOverviewState(),
    val financialSummary: FinancialSummaryState = FinancialSummaryState(),
    val recentActivities: List<ActivityItemState> = emptyList(),
    val lorriesList: List<LorryItemState> = emptyList(),
    val runningVehicles: List<DashboardVehicleCardUiState> = emptyList(),
    val stoppedVehicles: List<DashboardVehicleCardUiState> = emptyList(),
    val readyVehicles: List<DashboardVehicleCardUiState> = emptyList(),
    val isLorriesDialogVisible: Boolean = false,
    val isProfileDialogVisible: Boolean = false,
    val selectedNavIndex: Int = 0
)

class OwnerDashboardViewModel(
    private val sessionManager: SessionManager? = null,
    private val appContext: Context? = null,
    autoLoad: Boolean = true,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) : ViewModel() {

    companion object {
        private const val TAG = "OwnerDashboardVM"
        private const val TRACKING_POLL_INTERVAL_MS = 10_000L
        private const val FLEET_SYNC_EVERY_N_TICKS = 3
    }

    var uiState by mutableStateOf(OwnerDashboardUiState())
        private set

    private var rawLorries: List<LorryCardUiState> = emptyList()
    private var rawTrackingList: List<LiveTrackingLorryUiState> = emptyList()
    private val reverseGeocodedLocationByLorryId = ConcurrentHashMap<Long, String>()
    private var pollingJob: Job? = null

    init {
        val savedName = sessionManager?.getFullName().orEmpty()
            .ifEmpty { sessionManager?.getUsername().orEmpty() }
            .ifEmpty { "Owner" }
        uiState = uiState.copy(
            ownerName = savedName,
            greeting = GreetingHelper.getGreeting()
        )
        if (autoLoad) {
            loadDashboard()
        }
    }

    fun updateGreeting(time: LocalTime = LocalTime.now()) {
        val newGreeting = GreetingHelper.getGreeting(time)
        if (uiState.greeting != newGreeting) {
            uiState = uiState.copy(greeting = newGreeting)
        }
    }

    fun loadDashboard() {
        if (uiState.isLoading || uiState.isRefreshing) return
        viewModelScope.launch {
            uiState = uiState.copy(
                isLoading = true,
                isFleetLoading = true,
                errorMessage = null,
                fleetErrorMessage = null,
                isOffline = !isNetworkConnected()
            )
            val result = loadAllDashboardData()
            uiState = uiState.copy(
                isLoading = false,
                isRefreshing = false,
                isFleetLoading = false,
                errorMessage = result.exceptionOrNull()?.message
            )
        }
    }

    fun refreshDashboard() {
        if (uiState.isLoading || uiState.isRefreshing) return
        updateGreeting()
        viewModelScope.launch {
            uiState = uiState.copy(
                isRefreshing = true,
                fleetErrorMessage = null,
                isOffline = !isNetworkConnected()
            )
            val result = loadAllDashboardData()
            uiState = uiState.copy(
                isRefreshing = false,
                isFleetLoading = false,
                errorMessage = result.exceptionOrNull()?.message
            )
        }
    }

    /**
     * Lifecycle-safe polling invoked only while Dashboard screen is visible and STARTED.
     * Refreshes running GPS coordinates every 10s and syncs full fleet if trip status transitions.
     */
    fun startLiveFleetPolling() {
        if (pollingJob?.isActive == true) return
        pollingJob = viewModelScope.launch {
            var tickCount = 0
            while (isActive) {
                delay(TRACKING_POLL_INTERVAL_MS)
                tickCount++
                val networkUp = isNetworkConnected()
                if (!networkUp) {
                    uiState = uiState.copy(isOffline = true)
                    rebuildAndPublishFleetSections(networkUp = false)
                    continue
                }

                val previousRunningKeys = rawLorries
                    .filter { FleetDashboardMapper.classifyCategory(it) == DashboardVehicleCategory.RUNNING }
                    .map { it.id to it.activeTripId }
                    .toSet()

                val trackingRes = withContext(Dispatchers.IO) { fetchRunningTrackingFromBackend() }
                if (trackingRes.isSuccess) {
                    val freshTracking = trackingRes.getOrThrow()
                    val currentTrackingKeys = freshTracking.map { it.lorryId to it.tripId }.toSet()
                    val shouldRefreshInventory = tickCount % FLEET_SYNC_EVERY_N_TICKS == 0 ||
                        currentTrackingKeys != previousRunningKeys ||
                        !uiState.hasLoadedFleetOnce

                    rawTrackingList = freshTracking
                    if (shouldRefreshInventory) {
                        coroutineScope {
                            val d = async(Dispatchers.IO) { fetchDashboardSummaryFromBackend() }
                            val l = async(Dispatchers.IO) { fetchDetailedLorriesFromBackend() }
                            d.await()
                            l.await().onSuccess { rawLorries = it }
                        }
                    }

                    resolveReverseGeocodedLocations(freshTracking)
                    uiState = uiState.copy(isOffline = false)
                    rebuildAndPublishFleetSections(networkUp = true)
                } else {
                    if (tickCount % FLEET_SYNC_EVERY_N_TICKS == 0) {
                        val l = withContext(Dispatchers.IO) { fetchDetailedLorriesFromBackend() }
                        l.onSuccess { rawLorries = it }
                    }
                    rebuildAndPublishFleetSections(networkUp = networkUp)
                }
            }
        }
    }

    fun stopLiveFleetPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    /**
     * Updates state deterministically from domain models for unit testing.
     */
    internal fun applyFleetSnapshotForTesting(
        lorries: List<LorryCardUiState>,
        trackingList: List<LiveTrackingLorryUiState>,
        reverseGeocodedNames: Map<Long, String> = emptyMap(),
        isNetworkAvailable: Boolean = true,
        nowEpochMillis: Long = nowProvider()
    ) {
        rawLorries = lorries
        rawTrackingList = trackingList
        reverseGeocodedLocationByLorryId.clear()
        reverseGeocodedLocationByLorryId.putAll(reverseGeocodedNames)
        uiState = uiState.copy(
            hasLoadedFleetOnce = true,
            isFleetLoading = false,
            fleetErrorMessage = null,
            isOffline = !isNetworkAvailable
        )
        rebuildAndPublishFleetSections(networkUp = isNetworkAvailable, nowEpochMillis = nowEpochMillis)
    }

    internal fun applyFleetErrorForTesting(message: String) {
        rawLorries = emptyList()
        rawTrackingList = emptyList()
        uiState = uiState.copy(
            isLoading = false,
            isRefreshing = false,
            isFleetLoading = false,
            fleetErrorMessage = message,
            runningVehicles = emptyList(),
            stoppedVehicles = emptyList(),
            readyVehicles = emptyList()
        )
    }

    fun showLorriesDialog() {
        uiState = uiState.copy(isLorriesDialogVisible = true)
        if (uiState.lorriesList.isEmpty()) {
            loadLorriesList()
        }
    }

    fun dismissLorriesDialog() {
        uiState = uiState.copy(isLorriesDialogVisible = false)
    }

    fun showProfileDialog() {
        uiState = uiState.copy(isProfileDialogVisible = true)
    }

    fun dismissProfileDialog() {
        uiState = uiState.copy(isProfileDialogVisible = false)
    }

    fun onNavItemSelected(index: Int) {
        uiState = uiState.copy(selectedNavIndex = index)
    }

    private fun loadLorriesList() {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { fetchDetailedLorriesFromBackend() }
            res.onSuccess {
                rawLorries = it
                uiState = uiState.copy(hasLoadedFleetOnce = true, fleetErrorMessage = null)
                rebuildAndPublishFleetSections(networkUp = isNetworkConnected())
            }
        }
    }

    private suspend fun loadAllDashboardData(): Result<Unit> = coroutineScope {
        val dashboardDeferred = async(Dispatchers.IO) { fetchDashboardSummaryFromBackend() }
        val lorriesDeferred = async(Dispatchers.IO) { fetchDetailedLorriesFromBackend() }
        val trackingDeferred = async(Dispatchers.IO) { fetchRunningTrackingFromBackend() }

        val dashboardRes = dashboardDeferred.await()
        val lorriesRes = lorriesDeferred.await()
        val trackingRes = trackingDeferred.await()

        if (lorriesRes.isSuccess) {
            rawLorries = lorriesRes.getOrThrow()
            uiState = uiState.copy(
                hasLoadedFleetOnce = true,
                fleetErrorMessage = null
            )
        } else if (!uiState.hasLoadedFleetOnce) {
            uiState = uiState.copy(
                fleetErrorMessage = lorriesRes.exceptionOrNull()?.message ?: "Unable to load fleet vehicles"
            )
        }

        if (trackingRes.isSuccess) {
            val freshTracking = trackingRes.getOrThrow()
            rawTrackingList = freshTracking
            resolveReverseGeocodedLocations(freshTracking)
        }

        if (rawLorries.isNotEmpty() || uiState.hasLoadedFleetOnce) {
            rebuildAndPublishFleetSections(networkUp = isNetworkConnected())
        }

        dashboardRes
    }

    private suspend fun resolveReverseGeocodedLocations(trackingList: List<LiveTrackingLorryUiState>) {
        if (appContext == null) return
        val activeIds = trackingList.map { it.lorryId }.toSet()
        reverseGeocodedLocationByLorryId.keys.retainAll(activeIds)

        for (item in trackingList) {
            val lat = item.latitude
            val lon = item.longitude
            if (item.hasGpsFix && lat != null && lon != null) {
                val resolved = CityCoordinateResolver.reverseGeocodeLocation(appContext, lat, lon)
                if (!resolved.isNullOrBlank()) {
                    reverseGeocodedLocationByLorryId[item.lorryId] = resolved
                } else {
                    reverseGeocodedLocationByLorryId.remove(item.lorryId)
                }
            } else {
                reverseGeocodedLocationByLorryId.remove(item.lorryId)
            }
        }
    }

    private fun rebuildAndPublishFleetSections(
        networkUp: Boolean,
        nowEpochMillis: Long = nowProvider()
    ) {
        val merged = FleetDashboardMapper.mergeFleetVehicles(
            lorries = rawLorries,
            trackingList = rawTrackingList,
            reverseGeocodedNames = reverseGeocodedLocationByLorryId.toMap(),
            isNetworkAvailable = networkUp,
            nowEpochMillis = nowEpochMillis
        )

        val legacyDialogList = rawLorries.map {
            LorryItemState(
                id = it.id,
                registrationNumber = it.registrationNumber,
                makeModel = it.makeModel,
                capacityTons = it.capacityTons,
                operationalStatus = it.operationalStatus,
                notes = it.notes.orEmpty()
            )
        }

        uiState = uiState.copy(
            fleetOverview = merged.summary,
            lorriesList = legacyDialogList,
            runningVehicles = merged.runningVehicles,
            stoppedVehicles = merged.stoppedVehicles,
            readyVehicles = merged.readyVehicles
        )
    }

    private fun fetchDashboardSummaryFromBackend(): Result<Unit> {
        val token = sessionManager?.getAccessToken()
        if (token.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Session token missing"))
        }

        val endpointUrl = ApiConfig.buildUrl("/api/owner/dashboard", sessionManager)
        return try {
            val res = HttpRetryHelper.executeGetWithColdStartRetry(
                endpointUrl = endpointUrl,
                token = token
            )
            when (res.statusCode) {
                HttpURLConnection.HTTP_OK -> {
                    val json = JSONObject(res.body.orEmpty())
                    val ownerName = json.optString("ownerName", uiState.ownerName)
                    val notifications = json.optInt("unreadNotificationsCount", 1)

                    val fleetObj = json.optJSONObject("fleetOverview")
                    val runningNow = fleetObj?.optLong("runningNow", 0L) ?: 0L
                    val readyToStart = fleetObj?.optLong("readyToStart", 0L) ?: 0L
                    val notReady = fleetObj?.optLong("notReady", 0L) ?: 0L
                    val totalLorries = fleetObj?.optLong("totalLorries", 0L) ?: 0L

                    val finObj = json.optJSONObject("financialSummary")
                    val monthLabel = finObj?.optString("monthLabel", "This month") ?: "This month"
                    val isSample = finObj?.optBoolean("isSample", false) ?: false
                    val incomeVal = finObj?.optDouble("income", 0.0) ?: 0.0
                    val expenseVal = finObj?.optDouble("expenses", 0.0) ?: 0.0
                    val profitVal = finObj?.optDouble("profit", 0.0) ?: 0.0
                    val totalTripsVal = finObj?.optLong("totalTrips", 0L) ?: 0L

                    val activitiesList = mutableListOf<ActivityItemState>()
                    val activitiesArr = json.optJSONArray("recentActivities")
                    if (activitiesArr != null) {
                        for (i in 0 until activitiesArr.length()) {
                            val act = activitiesArr.getJSONObject(i)
                            activitiesList.add(
                                ActivityItemState(
                                    id = act.optLong("id", i.toLong()),
                                    registrationNumber = act.optString("registrationNumber", ""),
                                    statusDescription = act.optString("statusDescription", ""),
                                    timeAgo = act.optString("timeAgo", ""),
                                    colorIndicator = act.optString("colorIndicator", "GREEN")
                                )
                            )
                        }
                    }

                    val effectiveOverview = if (uiState.hasLoadedFleetOnce) {
                        uiState.fleetOverview
                    } else {
                        FleetOverviewState(
                            runningNow = runningNow,
                            readyToStart = readyToStart,
                            notReady = notReady,
                            totalLorries = totalLorries
                        )
                    }

                    uiState = uiState.copy(
                        ownerName = ownerName,
                        unreadNotificationsCount = notifications,
                        fleetOverview = effectiveOverview,
                        financialSummary = FinancialSummaryState(
                            monthLabel = monthLabel,
                            isSample = isSample,
                            totalTrips = "$totalTripsVal",
                            totalTripsTrend = "↑ 12%",
                            income = formatCurrency(incomeVal),
                            incomeTrend = "↑ 15%",
                            expenses = formatCurrency(expenseVal),
                            expensesTrend = "↑ 8%",
                            profit = formatCurrency(profitVal),
                            profitTrend = "↑ 18%"
                        ),
                        recentActivities = activitiesList
                    )
                    Result.success(Unit)
                }

                HttpURLConnection.HTTP_UNAUTHORIZED -> {
                    handleUnauthorized()
                    Result.failure(Exception("Session expired. Please sign in again."))
                }

                else -> {
                    Result.failure(Exception(HttpRetryHelper.formatHttpErrorMessage(res.statusCode, res.body)))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching dashboard from $endpointUrl: ${e.message}")
            Result.failure(Exception(HttpRetryHelper.formatNetworkExceptionMessage(e), e))
        }
    }

    private fun fetchDetailedLorriesFromBackend(): Result<List<LorryCardUiState>> {
        val token = sessionManager?.getAccessToken()
            ?: return Result.failure(IllegalStateException("Session token missing"))
        val endpointUrl = ApiConfig.buildUrl("/api/owner/lorries", sessionManager)

        return try {
            val res = HttpRetryHelper.executeGetWithColdStartRetry(
                endpointUrl = endpointUrl,
                token = token
            )
            when (res.statusCode) {
                HttpURLConnection.HTTP_OK -> {
                    Result.success(FleetDashboardMapper.parseLorriesJsonArray(res.body.orEmpty()))
                }

                HttpURLConnection.HTTP_UNAUTHORIZED -> {
                    handleUnauthorized()
                    Result.failure(Exception("Session expired. Please sign in again."))
                }

                else -> {
                    Result.failure(Exception(HttpRetryHelper.formatHttpErrorMessage(res.statusCode, res.body)))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch lorries: ${e.message}")
            Result.failure(Exception(HttpRetryHelper.formatNetworkExceptionMessage(e), e))
        }
    }

    private fun fetchRunningTrackingFromBackend(): Result<List<LiveTrackingLorryUiState>> {
        val token = sessionManager?.getAccessToken()
            ?: return Result.failure(IllegalStateException("Session token missing"))
        val endpointUrl = ApiConfig.buildUrl("/api/owner/tracking/running-lorries", sessionManager)

        return try {
            val res = HttpRetryHelper.executeGetWithColdStartRetry(
                endpointUrl = endpointUrl,
                token = token,
                maxTransientRetries = 0
            )
            when (res.statusCode) {
                HttpURLConnection.HTTP_OK -> {
                    Result.success(FleetDashboardMapper.parseTrackingJsonArray(res.body.orEmpty()))
                }

                HttpURLConnection.HTTP_UNAUTHORIZED -> {
                    handleUnauthorized()
                    Result.failure(Exception("Session expired. Please sign in again."))
                }

                else -> {
                    Result.failure(Exception(HttpRetryHelper.formatHttpErrorMessage(res.statusCode, res.body)))
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Tracking fetch warning: ${e.message}")
            Result.failure(Exception(HttpRetryHelper.formatNetworkExceptionMessage(e), e))
        }
    }

    private fun handleUnauthorized() {
        Log.w(TAG, "Backend returned HTTP 401 Unauthorized - clearing session")
        sessionManager?.clearSession()
        uiState = uiState.copy(isSessionExpired = true)
    }

    private fun isNetworkConnected(): Boolean {
        val ctx = appContext ?: return true
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            true
        }
    }

    private fun formatCurrency(amount: Double): String {
        return try {
            val locale = Locale.Builder().setLanguage("en").setRegion("IN").build()
            val formatter = NumberFormat.getCurrencyInstance(locale)
            formatter.maximumFractionDigits = 0
            val formatted = formatter.format(amount)
            if (!formatted.startsWith("₹")) {
                "₹" + NumberFormat.getNumberInstance(locale).format(amount.toLong())
            } else {
                formatted
            }
        } catch (e: Exception) {
            "₹" + amount.toLong().toString()
        }
    }

    override fun onCleared() {
        stopLiveFleetPolling()
        super.onCleared()
    }
}
