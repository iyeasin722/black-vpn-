package com.tahmidx.vpn.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tahmidx.vpn.R
import com.tahmidx.vpn.data.CatalogServer
import com.tahmidx.vpn.data.Country
import com.tahmidx.vpn.data.ServerSelectionMode
import com.tahmidx.vpn.ui.catalog.LoadState
import com.tahmidx.vpn.ui.components.CountryAccordionHeader
import com.tahmidx.vpn.ui.components.CountryFlagBadge
import com.tahmidx.vpn.ui.components.EmptyState
import com.tahmidx.vpn.ui.components.ExpressiveErrorState
import com.tahmidx.vpn.ui.components.RewireCard
import com.tahmidx.vpn.ui.components.RewireChip
import com.tahmidx.vpn.ui.components.RewireDivider
import com.tahmidx.vpn.ui.components.RewireOutlinedButton
import com.tahmidx.vpn.ui.components.RewirePrimaryButton
import com.tahmidx.vpn.ui.components.RewireSearchField
import com.tahmidx.vpn.ui.components.ServerCard
import com.tahmidx.vpn.ui.components.SkeletonServerCard
import com.tahmidx.vpn.ui.locations.GatewayProtocolFilter
import com.tahmidx.vpn.ui.locations.GatewaySortOrder
import com.tahmidx.vpn.ui.locations.LatencyEvaluator
import com.tahmidx.vpn.ui.locations.LatencyViewModel
import com.tahmidx.vpn.ui.locations.LocationsFilterLogic
import com.tahmidx.vpn.ui.locations.LocationsUiState
import com.tahmidx.vpn.ui.locations.PingSummary
import com.tahmidx.vpn.ui.locations.ServerLatencyState
import com.tahmidx.vpn.ui.theme.LocalRewireAccent
import com.tahmidx.vpn.ui.theme.TahmidxMotion
import com.tahmidx.vpn.ui.theme.TahmidxSpacing

/**
 * Server location selection screen for browsing, filtering, sorting, and
 * switching between VPN gateway nodes.
 *
 * State is owned by [com.tahmidx.vpn.ui.locations.LocationsViewModel],
 * [com.tahmidx.vpn.ui.catalog.CatalogViewModel], and [LatencyViewModel].
 */
@Composable
fun LocationsScreen(
    countries: LoadState<List<Country>>,
    servers: LoadState<List<CatalogServer>>,
    selectedServer: CatalogServer?,
    connectedServerId: Long?,
    selectionMode: ServerSelectionMode,
    favoriteServerIds: Set<Long>,
    canLoadMore: Boolean,
    isLoadingMore: Boolean,
    reduceMotion: Boolean,
    uiState: LocationsUiState,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onFavoritesOnlyChange: (Boolean) -> Unit,
    onProtocolFilterChange: (GatewayProtocolFilter) -> Unit,
    onSortOrderChange: (GatewaySortOrder) -> Unit,
    onResetFilters: () -> Unit,
    onToggleCountry: (Long) -> Unit,
    onEnsureSingleCountryExpanded: (Collection<Long>) -> Unit,
    onSelectAutomatic: () -> Unit,
    onServerSelected: (CatalogServer) -> Unit,
    onServerConnect: (CatalogServer) -> Unit,
    onToggleFavorite: (Long) -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onImport: () -> Unit,
    onDeleteSelected: () -> Unit,
    profileMessage: String?,
    contentPadding: PaddingValues,
) {
    val grouped: Map<Long, List<CatalogServer>> = remember(servers) {
        (servers as? LoadState.Data)?.value.orEmpty().groupBy { it.country.id }
    }
    val loadedServers = (servers as? LoadState.Data)?.value.orEmpty()
    val countryMap = remember(countries, servers) {
        linkedMapOf<Long, Country>().apply {
            (countries as? LoadState.Data)?.value?.forEach { this[it.id] = it }
            loadedServers.forEach { putIfAbsent(it.country.id, it.country) }
        }
    }

    val latencyViewModel: LatencyViewModel = viewModel()
    val latencies by latencyViewModel.latencies.collectAsStateWithLifecycle()
    val latencyStatuses by latencyViewModel.statuses.collectAsStateWithLifecycle()
    val probing by latencyViewModel.probing.collectAsStateWithLifecycle()
    val pingSummary = remember(loadedServers, latencyStatuses) {
        LatencyEvaluator.summarize(loadedServers, latencyStatuses)
    }

    LaunchedEffect(countryMap.keys, servers) {
        if (servers is LoadState.Data) {
            onEnsureSingleCountryExpanded(countryMap.keys)
        }
    }
    LaunchedEffect(uiState.expandedCountryIds, servers) {
        if (servers is LoadState.Data) {
            val expandedServers = servers.value.filter { it.country.id in uiState.expandedCountryIds }
            if (expandedServers.isNotEmpty()) latencyViewModel.request(expandedServers)
        }
    }
    LaunchedEffect(uiState.favoritesOnly, favoriteServerIds, servers) {
        if (uiState.favoritesOnly && servers is LoadState.Data) {
            val favoriteServers = servers.value.filter { it.id in favoriteServerIds }
            if (favoriteServers.isNotEmpty()) latencyViewModel.request(favoriteServers)
        }
    }

    val canProbeLatency = pingSummary.testableCount > 0

    BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val tablet = maxWidth >= 760.dp
        val horizontal = if (tablet) 32.dp else 20.dp
        val maxContent = if (tablet) 680.dp else 560.dp
        Column(
            modifier = Modifier
                .widthIn(max = maxContent)
                .fillMaxSize()
                .padding(horizontal = horizontal)
                .padding(
                    top = contentPadding.calculateTopPadding() + TahmidxSpacing.md,
                    bottom = contentPadding.calculateBottomPadding(),
                ),
        ) {
            // Header row with title, node count summary, and latency refresh button.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Locations",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = locationSummary(countries, servers),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (canProbeLatency) {
                    IconButton(
                        onClick = { latencyViewModel.refresh(loadedServers) },
                        enabled = !probing,
                        modifier = Modifier.testTag("locations_refresh_latency_button"),
                    ) {
                        if (probing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = LocalRewireAccent.current.content,
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_refresh),
                                contentDescription = "Refresh gateway latency",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(TahmidxSpacing.sm))

            // Compact active / selected gateway card with import and remove actions.
            ActiveGatewayCard(
                selectedServer = selectedServer,
                selectionMode = selectionMode,
                connected = selectedServer != null && selectedServer.id == connectedServerId,
                latencyState = selectedServer?.let { latencyStatuses[it.id] },
                onDeleteSelected = if (selectedServer != null) onDeleteSelected else null,
                onImport = onImport,
            )

            if (canProbeLatency) {
                Spacer(Modifier.height(8.dp))
                LivePingSummaryStrip(
                    summary = pingSummary,
                    probing = probing,
                    onTestAll = { latencyViewModel.refresh(loadedServers) },
                )
            }

            if (profileMessage != null) {
                Text(
                    text = profileMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }

            Spacer(Modifier.height(10.dp))

            AutomaticServerRow(
                selected = selectionMode == ServerSelectionMode.AUTO,
                onClick = onSelectAutomatic,
            )
            RewireDivider(startInset = 0)

            Spacer(Modifier.height(10.dp))
            RewireSearchField(
                value = uiState.query,
                onValueChange = onQueryChange,
                placeholder = "Search country, node, host, or protocol",
                modifier = Modifier.testTag("locations_search_input"),
                trailingIcon = if (uiState.query.isNotEmpty()) {
                    {
                        TextButton(
                            onClick = onClearQuery,
                            modifier = Modifier.testTag("locations_search_clear"),
                        ) {
                            Text("Clear", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                } else {
                    null
                },
            )
            Spacer(Modifier.height(4.dp))

            // Primary underline tabs: All / Favorites.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LocationFilterTab(
                    label = "All",
                    selected = !uiState.favoritesOnly,
                    testTag = "locations_tab_all",
                    onClick = { onFavoritesOnlyChange(false) },
                )
                LocationFilterTab(
                    label = "Favorites (${favoriteServerIds.size})",
                    selected = uiState.favoritesOnly,
                    testTag = "locations_tab_favorites",
                    onClick = { onFavoritesOnlyChange(true) },
                )
            }
            RewireDivider(startInset = 0)

            // Secondary filter & sort chips row (only relevant once gateways are loaded).
            if (servers is LoadState.Data && loadedServers.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GatewayProtocolFilter.entries.forEach { filter ->
                        val label = if (filter == GatewayProtocolFilter.ALL) "All" else filter.label
                        RewireChip(
                            label = label,
                            selected = uiState.protocolFilter == filter,
                            onClick = { onProtocolFilterChange(filter) },
                            modifier = Modifier.testTag("locations_proto_${filter.name.lowercase()}"),
                        )
                    }
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(20.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    )
                    GatewaySortOrder.entries.forEach { order ->
                        RewireChip(
                            label = order.label,
                            selected = uiState.sortOrder == order,
                            onClick = { onSortOrderChange(order) },
                            modifier = Modifier.testTag("locations_sort_${order.name.lowercase()}"),
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                when (servers) {
                    LoadState.Loading -> items(6) { SkeletonServerCard() }

                    LoadState.Empty -> item {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            EmptyState(
                                title = "No gateway nodes yet",
                                description = "Import an OpenVPN (.ovpn) profile to add a gateway node and switch between servers.",
                            )
                            RewirePrimaryButton(
                                text = "Import .ovpn profile",
                                onClick = onImport,
                                modifier = Modifier.testTag("locations_empty_import_button"),
                            )
                        }
                    }

                    is LoadState.Error -> item {
                        ExpressiveErrorState(
                            title = "Could not load locations",
                            description = servers.message,
                            onRetry = onRetry,
                        )
                    }

                    is LoadState.Data -> {
                        val visible = LocationsFilterLogic.filterAndSort(
                            countries = countryMap.values,
                            serversByCountry = grouped,
                            uiState = uiState,
                            favoriteIds = favoriteServerIds,
                            latencies = latencies,
                        )

                        if (visible.isEmpty()) {
                            item {
                                if (uiState.favoritesOnly) {
                                    val hasAnyLoadedFavorite = loadedServers.any { it.id in favoriteServerIds }
                                    EmptyState(
                                        title = if (hasAnyLoadedFavorite) "No matching favorites" else "No favorites yet",
                                        description = when {
                                            hasAnyLoadedFavorite ->
                                                "Adjust your search or protocol filter to view your favorite nodes."
                                            favoriteServerIds.isNotEmpty() ->
                                                "Your saved favorites are no longer in the current catalog."
                                            else ->
                                                "Tap the star on any gateway node to keep it here for quick switching."
                                        },
                                        actionLabel = if (uiState.hasActiveFilters) "Reset filters" else null,
                                        onAction = if (uiState.hasActiveFilters) onResetFilters else null,
                                    )
                                } else {
                                    EmptyState(
                                        title = "No gateway nodes found",
                                        description = "Try a different search term or reset the active protocol filter.",
                                        actionLabel = if (uiState.hasActiveFilters) "Reset filters" else null,
                                        onAction = if (uiState.hasActiveFilters) onResetFilters else null,
                                    )
                                }
                            }
                        }

                        items(visible, key = { "country-${it.first.id}" }) { (country, countryServers) ->
                            val expanded = country.id in uiState.expandedCountryIds ||
                                uiState.query.isNotBlank() ||
                                uiState.protocolFilter != GatewayProtocolFilter.ALL
                            Column {
                                CountryAccordionHeader(
                                    countryName = country.name,
                                    countryCode = country.code,
                                    count = countryServers.size,
                                    expanded = expanded,
                                    reduceMotion = reduceMotion,
                                    onClick = { onToggleCountry(country.id) },
                                )
                                AnimatedVisibility(
                                    visible = expanded,
                                    enter = expandVertically(
                                        animationSpec = tween(
                                            if (reduceMotion) 0 else TahmidxMotion.standard,
                                        ),
                                    ) + fadeIn(),
                                    exit = shrinkVertically(
                                        animationSpec = tween(
                                            if (reduceMotion) 0 else TahmidxMotion.quick,
                                        ),
                                    ) + fadeOut(),
                                ) {
                                    Column {
                                        RewireDivider(startInset = 38)
                                        if (countryServers.isEmpty()) {
                                            Text(
                                                text = if (uiState.favoritesOnly) {
                                                    "No favorites in this group."
                                                } else {
                                                    "No gateway nodes available in this group."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(
                                                    start = 38.dp,
                                                    end = TahmidxSpacing.md,
                                                    top = TahmidxSpacing.sm,
                                                    bottom = TahmidxSpacing.sm,
                                                ),
                                            )
                                        } else {
                                            countryServers.forEachIndexed { index, server ->
                                                ServerCard(
                                                    server = server,
                                                    selected = server.id == selectedServer?.id,
                                                    connected = server.id == connectedServerId,
                                                    favorite = server.id in favoriteServerIds,
                                                    latencyMs = latencies[server.id],
                                                    latencyState = latencyStatuses[server.id],
                                                    onTestLatency = if (LatencyEvaluator.canProbe(server)) {
                                                        { latencyViewModel.testServer(server) }
                                                    } else {
                                                        null
                                                    },
                                                    onClick = { onServerSelected(server) },
                                                    onToggleFavorite = { onToggleFavorite(server.id) },
                                                    onConnect = { onServerConnect(server) },
                                                )
                                                if (index != countryServers.lastIndex) {
                                                    RewireDivider(startInset = 38)
                                                }
                                            }
                                        }
                                    }
                                }
                                RewireDivider(startInset = 0)
                            }
                        }

                        if (uiState.favoritesOnly) {
                            val missing = LocationListLogic.missingFavoriteCount(favoriteServerIds, loadedServers)
                            if (missing > 0) {
                                item {
                                    Text(
                                        text = if (missing == 1) {
                                            "1 saved favorite is no longer in the catalog and cannot be connected."
                                        } else {
                                            "$missing saved favorites are no longer in the catalog and cannot be connected."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                    )
                                }
                            }
                        }

                        if (canLoadMore) {
                            item {
                                Spacer(Modifier.height(10.dp))
                                RewireOutlinedButton(
                                    text = if (isLoadingMore) "Loading…" else "Load more locations",
                                    onClick = onLoadMore,
                                    enabled = !isLoadingMore,
                                    modifier = Modifier.fillMaxWidth().testTag("locations_load_more_button"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LivePingSummaryStrip(
    summary: PingSummary,
    probing: Boolean,
    onTestAll: () -> Unit,
) {
    val accent = LocalRewireAccent.current
    val scheme = MaterialTheme.colorScheme
    val statusText = when {
        probing -> "Testing live ping (${summary.testingCount} active)…"
        summary.reachableCount > 0 -> buildString {
            summary.fastestMs?.let { append("Fastest ").append(it).append(" ms") }
            summary.averageMs?.let {
                if (isNotEmpty()) append(" · ")
                append("Avg ").append(it).append(" ms")
            }
            append(" · ${summary.reachableCount}/${summary.testableCount} online")
        }
        summary.unreachableCount > 0 -> "No gateways responded (${summary.unreachableCount} timeout)"
        else -> "Tap any node or Test all for live TCP ping"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("locations_ping_summary")
            .clip(RoundedCornerShape(12.dp))
            .background(scheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = statusText,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onTestAll,
            enabled = !probing,
            modifier = Modifier.testTag("locations_test_all_ping_button"),
        ) {
            Text(
                text = if (probing) "Testing…" else "Test all",
                style = MaterialTheme.typography.labelMedium,
                color = if (probing) scheme.onSurfaceVariant else accent.content,
            )
        }
    }
}

@Composable
private fun ActiveGatewayCard(
    selectedServer: CatalogServer?,
    selectionMode: ServerSelectionMode,
    connected: Boolean,
    latencyState: ServerLatencyState?,
    onDeleteSelected: (() -> Unit)?,
    onImport: () -> Unit,
) {
    val accent = LocalRewireAccent.current
    val scheme = MaterialTheme.colorScheme
    RewireCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selectedServer != null) {
                CountryFlagBadge(selectedServer.country.code, selectedServer.country.name, size = 32.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(scheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_nav_globe),
                        contentDescription = null,
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (connected) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accent.fill),
                        )
                    }
                    Text(
                        text = when {
                            connected -> "Active gateway"
                            selectionMode == ServerSelectionMode.AUTO -> "Automatic selection"
                            selectedServer != null -> "Selected gateway"
                            else -> "No gateway selected"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.6.sp),
                        color = if (connected) accent.content else scheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = selectedServer?.name ?: if (selectionMode == ServerSelectionMode.AUTO) {
                        "Best available node"
                    } else {
                        "Choose or import a node"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (selectedServer != null) {
                    val details = buildString {
                        append(selectedServer.protocol.uppercase())
                        val endpoint = selectedServer.description
                            ?: if (selectedServer.hostnameOrIp.isNotBlank() && selectedServer.port in 1..65535) {
                                "${selectedServer.hostnameOrIp}:${selectedServer.port}"
                            } else {
                                null
                            }
                        if (!endpoint.isNullOrBlank()) append(" · ").append(endpoint)
                        when (latencyState) {
                            is ServerLatencyState.Reachable -> append(" · ").append(latencyState.latencyMs).append(" ms")
                            ServerLatencyState.Testing -> append(" · testing…")
                            ServerLatencyState.Unreachable -> append(" · timeout")
                            else -> Unit
                        }
                    }
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (onDeleteSelected != null) {
                IconButton(
                    onClick = onDeleteSelected,
                    modifier = Modifier.testTag("locations_remove_selected_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_trash),
                        contentDescription = "Remove selected profile",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
            TextButton(
                onClick = onImport,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.testTag("locations_import_button"),
            ) {
                Text(
                    text = "Import",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent.content,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun LocationFilterTab(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val accent = LocalRewireAccent.current
    Column(
        modifier = Modifier
            .testTag(testTag)
            .minimumInteractiveComponentSize()
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.height(5.dp))
        Canvas(Modifier.width(24.dp).height(2.dp)) {
            if (selected) drawRect(color = accent.fill)
            else drawRect(color = Color.Transparent)
        }
    }
}

@Composable
private fun AutomaticServerRow(
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = LocalRewireAccent.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("locations_automatic_row")
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .border(
                    width = 1.5.dp,
                    color = if (selected) accent.content else MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Canvas(Modifier.size(8.dp)) { drawCircle(color = accent.fill) }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = "Automatic",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = "Random eligible gateway node for each new connection",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = "Automatic selected",
                tint = accent.content,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun locationSummary(
    countries: LoadState<List<Country>>,
    servers: LoadState<List<CatalogServer>>,
): String = when {
    servers is LoadState.Data && countries is LoadState.Data -> {
        val countryCount = countries.value.size
        val serverCount = servers.value.size
        "$countryCount ${if (countryCount == 1) "group" else "groups"} · " +
            "$serverCount ${if (serverCount == 1) "gateway node" else "gateway nodes"}"
    }
    countries is LoadState.Data -> "${countries.value.size} groups available"
    countries is LoadState.Loading || servers is LoadState.Loading -> "Loading gateway nodes…"
    countries is LoadState.Empty -> "No locations returned"
    countries is LoadState.Error -> "Location details are temporarily unavailable"
    else -> "VPN gateway nodes"
}
