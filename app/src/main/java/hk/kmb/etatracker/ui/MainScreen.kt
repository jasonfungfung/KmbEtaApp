package hk.kmb.etatracker.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hk.kmb.etatracker.data.RouteStopUi
import hk.kmb.etatracker.ui.components.HeaderSign
import hk.kmb.etatracker.ui.components.RouteHeaderAndTabs
import hk.kmb.etatracker.ui.components.SearchSection
import hk.kmb.etatracker.ui.components.StopCard
import hk.kmb.etatracker.ui.components.TimetableSection
import hk.kmb.etatracker.ui.theme.KmbRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MainScreen(
    viewModel: MainViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val focusRequester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()

    // Track foreground lifecycle for 30s auto-refresh
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setForeground(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setForeground(false)
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Location permission launcher — ONLY triggered when user taps 「📍 最近車站」
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.locateNearestStop()
        } else {
            viewModel.onLocationPermissionDenied()
        }
    }

    val onLocateClick: () -> Unit = {
        val fineGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        if (fineGranted || coarseGranted) {
            viewModel.locateNearestStop()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val onStopClick: (RouteStopUi) -> Unit = { stop ->
        if (stop.lat != 0.0 && stop.lng != 0.0) {
            val uri = Uri.parse(
                "https://www.google.com/maps/dir/?api=1&destination=${stop.lat},${stop.lng}&travelmode=walking"
            )
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(intent)
            }.onFailure {
                scope.launch {
                    snackbarHostState.showSnackbar("未能開啟 Google Maps")
                }
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("此車站暫時未有座標資料")
            }
        }
    }

    // Item index offsets inside LazyColumn
    val stopsStartIndex = remember(uiState.variants.isNotEmpty(), uiState.routeData != null) {
        var idx = 2 // 0: HeaderSign, 1: SearchSection
        if (uiState.variants.isNotEmpty() || uiState.routeData != null) idx += 1
        idx
    }

    // Listen to one-shot UI events
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }

                is UiEvent.ScrollToStop -> {
                    val target = (stopsStartIndex + event.stopListIndex).coerceAtLeast(0)
                    runCatching { listState.animateScrollToItem(target) }
                }

                UiEvent.ScrollToTimetable -> {
                    val count = uiState.routeData?.stops?.size ?: 0
                    val target = stopsStartIndex + count
                    runCatching { listState.animateScrollToItem(target) }
                }

                UiEvent.ScrollToTopAndSelectInput -> {
                    runCatching { listState.animateScrollToItem(0) }
                    delay(120)
                    runCatching { focusRequester.requestFocus() }
                    viewModel.selectAllRouteInput()
                }
            }
        }
    }

    val showScrollToTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 300
        }
    }

    val isCurrentFavorite = uiState.activeRoute != null &&
        uiState.favorites.contains(uiState.activeRoute)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .imePadding(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 14.dp,
                    end = 14.dp,
                    top = 12.dp,
                    bottom = 88.dp
                ),
                verticalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                // Item 0: Bus Stop Sign Header
                item(key = "header_sign") {
                    HeaderSign()
                    Spacer(modifier = Modifier.height(14.dp))
                }

                // Item 1: Search bar + Quick routes + Favorites + Recent
                item(key = "search_section") {
                    SearchSection(
                        routeInput = uiState.routeInput,
                        activeRoute = uiState.activeRoute,
                        favorites = uiState.favorites,
                        recentSearches = uiState.recentSearches,
                        focusRequester = focusRequester,
                        onValueChange = viewModel::onRouteInputChange,
                        onClear = viewModel::clearInput,
                        onSearch = { route -> viewModel.searchRoute(route, recordRecent = true) }
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Item 2 (conditional): Direction switcher + route summary card
                if (uiState.variants.isNotEmpty() || uiState.routeData != null) {
                    item(key = "route_header") {
                        RouteHeaderAndTabs(
                            variants = uiState.variants,
                            selectedVariantKey = uiState.selectedVariantKey,
                            routeData = uiState.routeData,
                            isFavorite = isCurrentFavorite,
                            isRefreshingEta = uiState.isRefreshingEta,
                            isLocating = uiState.isLocating,
                            secondsToRefresh = uiState.secondsToRefresh,
                            onSelectVariant = viewModel::selectVariant,
                            onToggleFavorite = { viewModel.toggleFavorite() },
                            onRefreshClick = { viewModel.refreshEtasNow(showErrors = true) },
                            onLocateClick = onLocateClick,
                            onScrollToTimetable = viewModel::requestScrollToTimetable
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                // Loading state
                if (uiState.isLoadingRoute) {
                    item(key = "loading") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(color = KmbRed)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "正在載入路線及車站資料…",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else if (uiState.errorMessage != null) {
                    // Friendly error state
                    item(key = "error") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, KmbRed.copy(alpha = 0.5f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = null,
                                    tint = KmbRed,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = uiState.errorMessage.orEmpty(),
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    val data = uiState.routeData
                    if (data != null) {
                        // Stops list
                        itemsIndexed(
                            items = data.stops,
                            key = { _, stop -> "${data.variant.key}_${stop.seq}_${stop.kmbStopId}" }
                        ) { index, stop ->
                            StopCard(
                                stop = stop,
                                isFirst = index == 0,
                                isLast = index == data.stops.lastIndex,
                                isNearest = uiState.nearestStopSeq == stop.seq,
                                fullFare = data.fullFare,
                                onStopClick = onStopClick
                            )
                        }

                        // Timetable section right after stop list
                        item(key = "timetable") {
                            Spacer(modifier = Modifier.height(20.dp))
                            TimetableSection(
                                groups = data.timetableGroups,
                                fromJointRecord = data.timetableFromJointRecord
                            )
                        }

                        // Footer note
                        item(key = "footer_note") {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "數據來源：九巴 / 城巴開放數據、data.hkbus.app\n按車站名稱可開啟 Google Maps 步行路線",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // Floating 「↑ 回到頂部」 button
            AnimatedVisibility(
                visible = showScrollToTop,
                enter = fadeIn() + scaleIn(),
                exit = fadeOut() + scaleOut(),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 16.dp, bottom = 18.dp)
            ) {
                Surface(
                    onClick = viewModel::requestScrollToTop,
                    shape = RoundedCornerShape(24.dp),
                    color = KmbRed,
                    shadowElevation = FloatingActionButtonDefaults.elevation().let { 6.dp }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowUpward,
                            contentDescription = "回到頂部",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "回到頂部",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}
