package com.lorryowner.app.ui.owner

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lorryowner.app.ui.components.ChevronRightIcon
import com.lorryowner.app.ui.components.ClockTimerIcon
import com.lorryowner.app.ui.components.DashboardTruckIcon
import com.lorryowner.app.ui.components.DriverCapIcon
import com.lorryowner.app.ui.components.HeroWhiteTruckGraphic
import com.lorryowner.app.ui.components.LocationPinIcon
import com.lorryowner.app.ui.theme.BhpCardBorder
import com.lorryowner.app.ui.theme.BhpCardWhite
import com.lorryowner.app.ui.theme.BhpDriverBlue
import com.lorryowner.app.ui.theme.BhpErrorRed
import com.lorryowner.app.ui.theme.BhpGold
import com.lorryowner.app.ui.theme.BhpGoldAccent
import com.lorryowner.app.ui.theme.BhpGoldDark
import com.lorryowner.app.ui.theme.BhpMaroonDark
import com.lorryowner.app.ui.theme.BhpMaroonPrimary
import com.lorryowner.app.ui.theme.BhpNotReadyAmber
import com.lorryowner.app.ui.theme.BhpNotReadyAmberBg
import com.lorryowner.app.ui.theme.BhpRunningGreen
import com.lorryowner.app.ui.theme.BhpRunningGreenBg
import com.lorryowner.app.ui.theme.BhpRunningGreenText
import com.lorryowner.app.ui.theme.BhpTextPrimary
import com.lorryowner.app.ui.theme.BhpTextSecondary
import java.util.Locale
import kotlin.math.roundToInt

private val BhpStoppedRedBg = Color(0xFFFEE2E2)
private val BhpStoppedRedText = Color(0xFFB91C1C)
private val BhpReadyYellowBg = Color(0xFFFEF08A)
private val BhpReadyYellowDot = Color(0xFFEAB308)
private val BhpReadyYellowText = Color(0xFF854D0E)
private val BhpPlateBgStart = Color(0xFFFFFBEB)
private val BhpPlateBgEnd = Color(0xFFFEF08A)
private val BhpPlateIndBlue = Color(0xFF1D4ED8)

@Composable
fun OwnerFleetTrackerDashboardSection(
    state: OwnerDashboardUiState,
    onRetryFleetClick: () -> Unit,
    onViewAllMyLorriesClick: () -> Unit,
    onViewAllRunningClick: () -> Unit,
    onViewAllStoppedClick: () -> Unit,
    onViewAllReadyClick: () -> Unit,
    onVehicleDetailsClick: (Long) -> Unit,
    onTrackLiveClick: (lorryId: Long, tripId: Long) -> Unit,
    onAddLorryClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // 1. Top Vehicle Status Summary Strip (Total, Running, Stopped, Ready)
        DashboardVehicleSummarySection(
            fleetOverview = state.fleetOverview,
            isOffline = state.isOffline,
            onTotalClick = onViewAllMyLorriesClick,
            onRunningClick = onViewAllRunningClick,
            onStoppedClick = onViewAllStoppedClick,
            onReadyClick = onViewAllReadyClick
        )

        // 2. Loading / Error / Empty / Active Horizontal Sections
        when {
            state.isFleetLoading && !state.hasLoadedFleetOnce -> {
                FleetLoadingCard()
            }

            state.fleetErrorMessage != null && !state.hasLoadedFleetOnce -> {
                FleetErrorCard(
                    message = state.fleetErrorMessage,
                    onRetry = onRetryFleetClick
                )
            }

            state.hasLoadedFleetOnce && state.fleetOverview.totalLorries == 0L -> {
                FleetEmptyStateCard(onAddLorryClick = onAddLorryClick)
            }

            else -> {
                if (state.fleetErrorMessage != null || state.isOffline) {
                    CompactSyncWarningBanner(
                        message = if (state.isOffline) {
                            "Offline mode — live GPS updates paused until connection returns."
                        } else {
                            state.fleetErrorMessage ?: "Unable to refresh latest fleet status."
                        },
                        onRetry = onRetryFleetClick
                    )
                }

                // A. RUNNING LORRIES (Most Prominent Horizontal Carousel)
                RunningLorriesCarouselSection(
                    vehicles = state.runningVehicles,
                    onViewAllClick = onViewAllRunningClick,
                    onVehicleDetailsClick = onVehicleDetailsClick,
                    onTrackLiveClick = onTrackLiveClick
                )

                // B. STOPPED LORRIES (Independent Horizontal Carousel)
                StoppedLorriesCarouselSection(
                    vehicles = state.stoppedVehicles,
                    onViewAllClick = onViewAllStoppedClick,
                    onVehicleDetailsClick = onVehicleDetailsClick
                )

                // C. READY LORRIES (Independent Horizontal Carousel)
                ReadyLorriesCarouselSection(
                    vehicles = state.readyVehicles,
                    onViewAllClick = onViewAllReadyClick,
                    onVehicleDetailsClick = onVehicleDetailsClick
                )
            }
        }
    }
}

@Composable
fun DashboardVehicleSummarySection(
    fleetOverview: FleetOverviewState,
    isOffline: Boolean,
    onTotalClick: () -> Unit,
    onRunningClick: () -> Unit,
    onStoppedClick: () -> Unit,
    onReadyClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp)
        ) {
            Column {
                Text(
                    text = "Fleet Overview",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = BhpTextPrimary,
                        fontSize = 16.sp
                    )
                )
                Text(
                    text = "Live status across your commercial lorries",
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = BhpTextSecondary,
                        fontSize = 11.5.sp
                    )
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = if (isOffline) BhpStoppedRedBg else if (fleetOverview.runningNow > 0) BhpRunningGreenBg else BhpMaroonPrimary.copy(alpha = 0.08f),
                border = BorderStroke(
                    1.dp,
                    if (isOffline) BhpErrorRed.copy(alpha = 0.35f)
                    else if (fleetOverview.runningNow > 0) BhpRunningGreen.copy(alpha = 0.35f)
                    else BhpMaroonPrimary.copy(alpha = 0.25f)
                )
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(
                                if (isOffline) BhpErrorRed
                                else if (fleetOverview.runningNow > 0) BhpRunningGreen
                                else BhpMaroonPrimary
                            )
                    )
                    Text(
                        text = if (isOffline) "OFFLINE" else if (fleetOverview.runningNow > 0) "LIVE FLEET" else "FLEET SYNCED",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (isOffline) BhpStoppedRedText else if (fleetOverview.runningNow > 0) BhpRunningGreenText else BhpMaroonPrimary,
                            letterSpacing = 0.4.sp
                        )
                    )
                }
            }
        }

        // 2x2 Summary Cards Grid (Total, Running, Stopped, Ready)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FleetSummaryMetricTile(
                    label = "Total Lorries",
                    count = fleetOverview.totalLorries,
                    dotColor = BhpMaroonPrimary,
                    badgeBg = BhpMaroonPrimary.copy(alpha = 0.10f),
                    accentColor = BhpMaroonPrimary,
                    icon = { DashboardTruckIcon(tint = BhpMaroonPrimary, modifier = Modifier.size(18.dp)) },
                    onClick = onTotalClick,
                    modifier = Modifier.weight(1f)
                )
                FleetSummaryMetricTile(
                    label = "Running Lorries",
                    count = fleetOverview.runningNow,
                    dotColor = BhpRunningGreen,
                    badgeBg = BhpRunningGreenBg,
                    accentColor = BhpRunningGreen,
                    icon = { LocationPinIcon(tint = BhpRunningGreen, modifier = Modifier.size(18.dp)) },
                    onClick = onRunningClick,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FleetSummaryMetricTile(
                    label = "Stopped Lorries",
                    count = fleetOverview.notReady,
                    dotColor = BhpErrorRed,
                    badgeBg = BhpStoppedRedBg,
                    accentColor = BhpErrorRed,
                    icon = { ClockTimerIcon(tint = BhpStoppedRedText, modifier = Modifier.size(18.dp)) },
                    onClick = onStoppedClick,
                    modifier = Modifier.weight(1f)
                )
                FleetSummaryMetricTile(
                    label = "Ready Lorries",
                    count = fleetOverview.readyToStart,
                    dotColor = BhpReadyYellowDot,
                    badgeBg = BhpReadyYellowBg,
                    accentColor = BhpGoldDark,
                    icon = { DashboardTruckIcon(tint = BhpReadyYellowText, modifier = Modifier.size(18.dp)) },
                    onClick = onReadyClick,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun FleetSummaryMetricTile(
    label: String,
    count: Long,
    dotColor: Color,
    badgeBg: Color,
    accentColor: Color,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = BhpCardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, BhpCardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(badgeBg)
                ) {
                    icon()
                }

                Text(
                    text = "$count",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        fontSize = 23.sp
                    )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = FontWeight.SemiBold,
                        color = BhpTextPrimary,
                        fontSize = 12.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun RunningLorriesCarouselSection(
    vehicles: List<DashboardVehicleCardUiState>,
    onViewAllClick: () -> Unit,
    onVehicleDetailsClick: (Long) -> Unit,
    onTrackLiveClick: (lorryId: Long, tripId: Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val infiniteTransition = rememberInfiniteTransition(label = "runningSectionPulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        FleetSectionHeader(
            title = "RUNNING LORRIES (${vehicles.size})",
            dotColor = BhpRunningGreen.copy(alpha = if (vehicles.isNotEmpty()) pulseAlpha else 0.6f),
            accentColor = BhpRunningGreenText,
            onViewAllClick = onViewAllClick
        )

        if (vehicles.isEmpty()) {
            SectionEmptyCard(
                emoji = "🚚",
                title = "No lorries currently running",
                subtitle = "Start a trip from Add Trip or Driver App to see live GPS location updates here."
            )
        } else {
            LazyRow(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(vehicles, key = { "running_${it.lorryId}" }) { vehicle ->
                    RunningDashboardLorryCard(
                        vehicle = vehicle,
                        pulseAlpha = pulseAlpha,
                        onViewDetailsClick = { onVehicleDetailsClick(vehicle.lorryId) },
                        onTrackLiveClick = {
                            val tripId = vehicle.activeTripId
                            if (tripId != null && tripId > 0L) {
                                onTrackLiveClick(vehicle.lorryId, tripId)
                            } else {
                                onVehicleDetailsClick(vehicle.lorryId)
                            }
                        },
                        modifier = Modifier.width(316.dp)
                    )
                }
            }

            if (vehicles.size > 1) {
                CarouselPaginationDots(listState = listState, count = vehicles.size, activeColor = BhpRunningGreen)
            }
        }
    }
}

@Composable
fun StoppedLorriesCarouselSection(
    vehicles: List<DashboardVehicleCardUiState>,
    onViewAllClick: () -> Unit,
    onVehicleDetailsClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    Column(modifier = modifier.fillMaxWidth()) {
        FleetSectionHeader(
            title = "STOPPED LORRIES (${vehicles.size})",
            dotColor = BhpErrorRed,
            accentColor = BhpStoppedRedText,
            onViewAllClick = onViewAllClick
        )

        if (vehicles.isEmpty()) {
            SectionEmptyCard(
                emoji = "🅿️",
                title = "No stopped vehicles",
                subtitle = "Vehicles under maintenance, loading, or parked unavailable will appear here."
            )
        } else {
            LazyRow(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(vehicles, key = { "stopped_${it.lorryId}" }) { vehicle ->
                    CompactStatusVehicleCard(
                        vehicle = vehicle,
                        onViewDetailsClick = { onVehicleDetailsClick(vehicle.lorryId) },
                        modifier = Modifier.width(284.dp)
                    )
                }
            }

            if (vehicles.size > 1) {
                CarouselPaginationDots(listState = listState, count = vehicles.size, activeColor = BhpErrorRed)
            }
        }
    }
}

@Composable
fun ReadyLorriesCarouselSection(
    vehicles: List<DashboardVehicleCardUiState>,
    onViewAllClick: () -> Unit,
    onVehicleDetailsClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    Column(modifier = modifier.fillMaxWidth()) {
        FleetSectionHeader(
            title = "READY LORRIES (${vehicles.size})",
            dotColor = BhpReadyYellowDot,
            accentColor = BhpReadyYellowText,
            onViewAllClick = onViewAllClick
        )

        if (vehicles.isEmpty()) {
            SectionEmptyCard(
                emoji = "✅",
                title = "No ready vehicles right now",
                subtitle = "Available vehicles ready for new trip dispatch will appear here."
            )
        } else {
            LazyRow(
                state = listState,
                flingBehavior = rememberSnapFlingBehavior(lazyListState = listState),
                contentPadding = PaddingValues(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(vehicles, key = { "ready_${it.lorryId}" }) { vehicle ->
                    CompactStatusVehicleCard(
                        vehicle = vehicle,
                        onViewDetailsClick = { onVehicleDetailsClick(vehicle.lorryId) },
                        modifier = Modifier.width(284.dp)
                    )
                }
            }

            if (vehicles.size > 1) {
                CarouselPaginationDots(listState = listState, count = vehicles.size, activeColor = BhpGoldDark)
            }
        }
    }
}

@Composable
private fun FleetSectionHeader(
    title: String,
    dotColor: Color,
    accentColor: Color,
    onViewAllClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = BhpTextPrimary,
                    fontSize = 13.5.sp,
                    letterSpacing = 0.5.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Surface(
            color = BhpCardWhite,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, BhpMaroonPrimary.copy(alpha = 0.25f)),
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClick = onViewAllClick)
        ) {
            Text(
                text = "View All →",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = BhpMaroonPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
                ),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun RunningDashboardLorryCard(
    vehicle: DashboardVehicleCardUiState,
    pulseAlpha: Float,
    onViewDetailsClick: () -> Unit,
    onTrackLiveClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = BhpCardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        border = BorderStroke(1.2.dp, BhpRunningGreen.copy(alpha = 0.45f)),
        modifier = modifier.clickable(onClick = onViewDetailsClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle Maroon-to-Green Top Accent Bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(BhpMaroonPrimary, BhpGold, BhpRunningGreen)
                        )
                    )
            )

            Column(modifier = Modifier.padding(14.dp)) {
                // Header: Truck illustration + License Plate + RUNNING status badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    VehicleTruckThumbnail(accentColor = BhpRunningGreen)

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        BhpLicensePlateBadge(registrationNumber = vehicle.registrationNumber)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = vehicle.makeModel.ifBlank { "Commercial Heavy Lorry" },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = BhpTextSecondary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    StatusBadgePill(
                        label = "RUNNING",
                        bgColor = BhpRunningGreenBg,
                        textColor = BhpRunningGreenText,
                        dotColor = BhpRunningGreen.copy(alpha = pulseAlpha)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Driver row
                DriverAssignmentRow(
                    driverName = vehicle.driverName,
                    driverPhone = vehicle.driverPhone
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Active Trip Route & Reference-inspired Progress Track
                RouteProgressPanel(vehicle = vehicle)

                Spacer(modifier = Modifier.height(10.dp))

                // Dynamic Live GPS Location Box
                RunningGpsLocationBox(vehicle = vehicle)

                Spacer(modifier = Modifier.height(12.dp))

                // Footer Actions: Track Live + View Details >
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = BhpRunningGreenBg,
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, BhpRunningGreen.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onTrackLiveClick)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        ) {
                            LocationPinIcon(tint = BhpRunningGreenText, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Live Map",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = BhpRunningGreenText,
                                    fontSize = 11.5.sp
                                )
                            )
                        }
                    }

                    ViewDetailsPillButton(onClick = onViewDetailsClick)
                }
            }
        }
    }
}

@Composable
private fun CompactStatusVehicleCard(
    vehicle: DashboardVehicleCardUiState,
    onViewDetailsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isStopped = vehicle.category == DashboardVehicleCategory.STOPPED
    val borderColor = if (isStopped) BhpErrorRed.copy(alpha = 0.32f) else BhpGold.copy(alpha = 0.65f)
    val topBarColor = if (isStopped) BhpErrorRed else BhpGold

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = BhpCardWhite),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.clickable(onClick = onViewDetailsClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(topBarColor)
            )

            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    VehicleTruckThumbnail(
                        accentColor = if (isStopped) BhpErrorRed else BhpGoldDark
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        BhpLicensePlateBadge(registrationNumber = vehicle.registrationNumber)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = vehicle.makeModel.ifBlank { "Commercial Lorry" },
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = BhpTextSecondary,
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    StatusBadgePill(
                        label = if (isStopped) "STOPPED" else "READY",
                        bgColor = if (isStopped) BhpStoppedRedBg else BhpReadyYellowBg,
                        textColor = if (isStopped) BhpStoppedRedText else BhpReadyYellowText,
                        dotColor = if (isStopped) BhpErrorRed else BhpReadyYellowDot
                    )

                    val rightTag = if (isStopped) {
                        FleetDashboardMapper.formatStoppedStatusLabel(vehicle.operationalStatus)
                    } else if (vehicle.capacityTons > 0) {
                        "${vehicle.capacityTons.roundToInt()}T Capacity"
                    } else {
                        "Ready to Dispatch"
                    }

                    Text(
                        text = rightTag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = BhpTextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                DriverAssignmentRow(
                    driverName = vehicle.driverName,
                    driverPhone = vehicle.driverPhone
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Strictly non-live status strip for STOPPED and READY cards
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, BhpCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        ClockTimerIcon(
                            tint = BhpTextSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val infoText = if (isStopped) {
                            if (!vehicle.lastTripDateFormatted.isNullOrBlank()) {
                                "Stopped • Last trip: ${vehicle.lastTripDateFormatted}"
                            } else {
                                "Vehicle stopped • Live GPS paused"
                            }
                        } else {
                            if (!vehicle.lastTripDateFormatted.isNullOrBlank()) {
                                "Ready for trip • Last trip: ${vehicle.lastTripDateFormatted}"
                            } else {
                                "Available for next trip dispatch"
                            }
                        }
                        Text(
                            text = infoText,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = BhpTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ViewDetailsPillButton(onClick = onViewDetailsClick)
                }
            }
        }
    }
}

@Composable
fun BhpLicensePlateBadge(
    registrationNumber: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        border = BorderStroke(1.3.dp, Color(0xFF1E293B)),
        shadowElevation = 1.dp,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(BhpPlateBgStart, BhpPlateBgEnd)
                    )
                )
        ) {
            // Blue IND highway plate strip
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .background(BhpPlateIndBlue)
                    .padding(horizontal = 4.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "IND",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.5.sp,
                        letterSpacing = 0.2.sp
                    )
                )
            }

            Text(
                text = registrationNumber.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF0F172A),
                    fontSize = 13.5.sp,
                    letterSpacing = 0.6.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun VehicleTruckThumbnail(accentColor: Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = Modifier.size(width = 58.dp, height = 46.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            HeroWhiteTruckGraphic(modifier = Modifier.size(width = 50.dp, height = 36.dp))
        }
    }
}

@Composable
private fun StatusBadgePill(
    label: String,
    bgColor: Color,
    textColor: Color,
    dotColor: Color
) {
    Surface(
        color = bgColor,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, textColor.copy(alpha = 0.22f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.ExtraBold,
                    color = textColor,
                    fontSize = 10.sp,
                    letterSpacing = 0.4.sp
                )
            )
        }
    }
}

@Composable
private fun DriverAssignmentRow(
    driverName: String?,
    driverPhone: String?
) {
    val hasDriver = !driverName.isNullOrBlank()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (hasDriver) Color(0xFFEFF6FF) else Color(0xFFF1F5F9))
        ) {
            DriverCapIcon(
                tint = if (hasDriver) BhpDriverBlue else BhpTextSecondary,
                modifier = Modifier.size(14.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (hasDriver) driverName!! else "No Driver Assigned",
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (hasDriver) FontWeight.Bold else FontWeight.Medium,
                    fontStyle = if (hasDriver) FontStyle.Normal else FontStyle.Italic,
                    color = if (hasDriver) BhpTextPrimary else BhpTextSecondary,
                    fontSize = 13.sp
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (hasDriver && !driverPhone.isNullOrBlank()) {
            Surface(
                color = Color(0xFFF1F5F9),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = driverPhone,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BhpTextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun RouteProgressPanel(vehicle: DashboardVehicleCardUiState) {
    val origin = vehicle.originLocation?.takeIf { it.isNotBlank() } ?: "Origin"
    val dest = vehicle.destinationLocation?.takeIf { it.isNotBlank() } ?: "Destination"
    val travelled = vehicle.distanceTravelledKm ?: 0.0
    val remaining = vehicle.remainingDistanceKm ?: 0.0
    val totalDist = travelled + remaining
    val progressFraction = if (totalDist > 0.5) {
        (travelled / totalDist).toFloat().coerceIn(0.10f, 0.94f)
    } else {
        0.18f
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFFAFAFC),
        border = BorderStroke(1.dp, BhpCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = origin,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = BhpTextPrimary,
                        fontSize = 12.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Text(
                    text = " ➔ ",
                    color = BhpMaroonPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )

                Text(
                    text = dest,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Bold,
                        color = BhpTextPrimary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.End
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Route Progress Track inspired by reference image
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFE2E8F0))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(BhpMaroonPrimary, BhpGold, BhpRunningGreen)
                            )
                        )
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val distSummary = if (totalDist > 0.5) {
                    "${travelled.roundToInt()} km done • ${remaining.roundToInt()} km left"
                } else {
                    vehicle.activeTripReference ?: "Trip in progress"
                }
                Text(
                    text = distSummary,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BhpTextSecondary,
                        fontSize = 10.5.sp
                    ),
                    maxLines = 1
                )

                Text(
                    text = vehicle.tripEtaFormatted ?: "Active Trip",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = BhpMaroonPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp
                    ),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun RunningGpsLocationBox(vehicle: DashboardVehicleCardUiState) {
    val bgColor: Color
    val borderColor: Color
    val accentColor: Color
    val tagLabel: String

    when (vehicle.gpsDisplayState) {
        GpsDisplayState.LIVE -> {
            bgColor = Color(0xFFECFDF5)
            borderColor = BhpRunningGreen.copy(alpha = 0.32f)
            accentColor = BhpRunningGreenText
            tagLabel = "LIVE GPS"
        }

        GpsDisplayState.STALE -> {
            bgColor = BhpNotReadyAmberBg
            borderColor = BhpNotReadyAmber.copy(alpha = 0.35f)
            accentColor = Color(0xFFB45309)
            tagLabel = "STALE GPS"
        }

        GpsDisplayState.UPDATING -> {
            bgColor = Color(0xFFF1F5F9)
            borderColor = BhpCardBorder
            accentColor = BhpTextSecondary
            tagLabel = "GPS SYNC"
        }

        GpsDisplayState.UNAVAILABLE -> {
            bgColor = Color(0xFFFEF2F2)
            borderColor = BhpErrorRed.copy(alpha = 0.30f)
            accentColor = BhpStoppedRedText
            tagLabel = "GPS OFF"
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    LocationPinIcon(tint = accentColor, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = vehicle.currentLocationText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Bold,
                            color = BhpTextPrimary,
                            fontSize = 12.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (vehicle.speedKmh != null && vehicle.gpsDisplayState != GpsDisplayState.UNAVAILABLE) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, borderColor)
                    ) {
                        Text(
                            text = "${vehicle.speedKmh.roundToInt()} km/h",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = accentColor,
                                fontSize = 10.sp
                            ),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = tagLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.ExtraBold,
                        color = accentColor,
                        fontSize = 9.5.sp,
                        letterSpacing = 0.4.sp
                    )
                )

                Text(
                    text = vehicle.lastGpsUpdateFormatted ?: "Location unavailable",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = accentColor,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.5.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ViewDetailsPillButton(onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = BhpMaroonPrimary,
        border = BorderStroke(1.2.dp, BhpGoldAccent),
        shadowElevation = 2.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Text(
                text = "View Details",
                style = MaterialTheme.typography.labelMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp
                )
            )
            Spacer(modifier = Modifier.width(4.dp))
            ChevronRightIcon(tint = BhpGold, modifier = Modifier.size(12.dp))
        }
    }
}

@Composable
private fun CarouselPaginationDots(
    listState: LazyListState,
    count: Int,
    activeColor: Color
) {
    val activeIndex by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (count - 1).coerceAtLeast(0)) }
    }

    Row(
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
    ) {
        for (i in 0 until count) {
            val isSelected = i == activeIndex
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .height(6.dp)
                    .width(if (isSelected) 16.dp else 6.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) activeColor else Color(0xFFCBD5E1))
            )
        }
    }
}

@Composable
private fun SectionEmptyCard(
    emoji: String,
    title: String,
    subtitle: String
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = BhpCardWhite),
        border = BorderStroke(1.dp, BhpCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Text(text = emoji, fontSize = 26.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        color = BhpTextPrimary,
                        fontSize = 13.5.sp
                    )
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = BhpTextSecondary,
                        fontSize = 11.5.sp
                    )
                )
            }
        }
    }
}

@Composable
private fun FleetLoadingCard() {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = BhpCardWhite),
        border = BorderStroke(1.dp, BhpCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp)
        ) {
            CircularProgressIndicator(color = BhpMaroonPrimary, modifier = Modifier.size(30.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Loading fleet vehicles & live GPS...",
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = BhpTextSecondary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
            )
        }
    }
}

@Composable
private fun FleetErrorCard(
    message: String,
    onRetry: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = BhpCardWhite),
        border = BorderStroke(1.dp, BhpErrorRed.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp)
        ) {
            Text("⚠️", fontSize = 30.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Unable to load fleet status",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = BhpTextPrimary,
                    fontSize = 15.sp
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = BhpTextSecondary,
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp
                )
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = BhpMaroonPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Retry", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FleetEmptyStateCard(onAddLorryClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = BhpCardWhite),
        border = BorderStroke(1.dp, BhpCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp)
        ) {
            Text("🚛", fontSize = 34.sp)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "No vehicles in your fleet yet",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    color = BhpTextPrimary,
                    fontSize = 15.sp
                )
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Add your first lorry to monitor running trips, GPS location, and dispatch readiness.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = BhpTextSecondary,
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp
                )
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onAddLorryClick,
                colors = ButtonDefaults.buttonColors(containerColor = BhpMaroonPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("+ Add Your First Lorry", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun CompactSyncWarningBanner(
    message: String,
    onRetry: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFFFFFBEB),
        border = BorderStroke(1.dp, BhpGoldDark.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall.copy(
                    color = Color(0xFF92400E),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onRetry) {
                Text(
                    text = "Retry",
                    color = BhpMaroonPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }
    }
}
