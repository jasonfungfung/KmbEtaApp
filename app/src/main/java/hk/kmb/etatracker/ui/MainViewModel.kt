package hk.kmb.etatracker.ui

import android.app.Application
import android.location.Location
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import hk.kmb.etatracker.data.BusRepository
import hk.kmb.etatracker.data.LoadedRouteData
import hk.kmb.etatracker.data.LocalStore
import hk.kmb.etatracker.data.RouteVariant
import hk.kmb.etatracker.util.GeoUtils
import hk.kmb.etatracker.util.LocationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class MainUiState(
    val routeInput: TextFieldValue = TextFieldValue(""),
    val activeRoute: String? = null,
    val variants: List<RouteVariant> = emptyList(),
    val selectedVariantKey: String? = null,
    val routeData: LoadedRouteData? = null,
    val isLoadingRoute: Boolean = false,
    val isRefreshingEta: Boolean = false,
    val secondsToRefresh: Int = MainViewModel.AUTO_REFRESH_SECONDS,
    val errorMessage: String? = null,
    val favorites: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val isLocating: Boolean = false,
    val nearestStopSeq: Int? = null,
    val nearestDistanceText: String? = null,
    val lastLocation: Location? = null,
    val isForeground: Boolean = true
)

sealed interface UiEvent {
    data class ShowMessage(val message: String) : UiEvent
    data class ScrollToStop(val stopListIndex: Int) : UiEvent
    data object ScrollToTimetable : UiEvent
    data object ScrollToTopAndSelectInput : UiEvent
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = BusRepository(application)
    private val store = LocalStore(application)

    private val _uiState = MutableStateFlow(
        MainUiState(
            favorites = store.getFavorites(),
            recentSearches = store.getRecentSearches()
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    private var loadJob: Job? = null
    private var etaJob: Job? = null
    private var autoRefreshJob: Job? = null
    private var locateJob: Job? = null

    init {
        viewModelScope.launch {
            repository.prefetchRouteFareIfNeeded()
        }
        val initialRoute = store.getLastRoute()
        if (!initialRoute.isNullOrBlank()) {
            searchRoute(initialRoute, recordRecent = false)
        } else {
            // Load 307 as a live default preview without cluttering recent searches
            searchRoute("307", recordRecent = false)
        }
        startAutoRefreshLoop()
    }

    fun onRouteInputChange(value: TextFieldValue) {
        val upper = value.text.uppercase().replace(" ", "")
        val clampedStart = value.selection.start.coerceIn(0, upper.length)
        val clampedEnd = value.selection.end.coerceIn(0, upper.length)
        _uiState.update {
            it.copy(
                routeInput = value.copy(
                    text = upper,
                    selection = TextRange(clampedStart, clampedEnd)
                )
            )
        }
    }

    fun clearInput() {
        _uiState.update { it.copy(routeInput = TextFieldValue("")) }
    }

    fun selectAllRouteInput() {
        _uiState.update { state ->
            val t = state.routeInput.text
            state.copy(routeInput = state.routeInput.copy(selection = TextRange(0, t.length)))
        }
    }

    fun setForeground(isForeground: Boolean) {
        _uiState.update { it.copy(isForeground = isForeground) }
    }

    fun searchRoute(routeOverride: String? = null, recordRecent: Boolean = true) {
        val raw = (routeOverride ?: _uiState.value.routeInput.text).trim().uppercase()
        if (raw.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "請輸入九巴路線編號（例如 307、74X、E41）") }
            return
        }
        if (!raw.matches(Regex("^[A-Z0-9]{1,6}$"))) {
            _uiState.update {
                it.copy(
                    routeInput = TextFieldValue(raw, TextRange(raw.length)),
                    errorMessage = "路線編號格式唔正確，請輸入英文字母或數字（例如 307、74X）",
                    variants = emptyList(),
                    selectedVariantKey = null,
                    routeData = null,
                    isLoadingRoute = false
                )
            }
            return
        }

        loadJob?.cancel()
        etaJob?.cancel()
        _uiState.update {
            it.copy(
                routeInput = TextFieldValue(raw, TextRange(raw.length)),
                isLoadingRoute = true,
                isRefreshingEta = false,
                errorMessage = null,
                nearestStopSeq = null,
                nearestDistanceText = null,
                secondsToRefresh = AUTO_REFRESH_SECONDS
            )
        }

        loadJob = viewModelScope.launch {
            try {
                val variants = repository.getRouteVariants(raw)
                if (variants.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            activeRoute = raw,
                            variants = emptyList(),
                            selectedVariantKey = null,
                            routeData = null,
                            isLoadingRoute = false,
                            errorMessage = "搵唔到九巴路線「$raw」。請檢查路線編號，或試吓 307、74X、E41、73X、271。"
                        )
                    }
                    return@launch
                }

                if (recordRecent) {
                    val updatedRecent = store.addRecentSearch(raw)
                    _uiState.update { it.copy(recentSearches = updatedRecent) }
                }
                store.setLastRoute(raw)

                val firstVariant = variants.first()
                _uiState.update {
                    it.copy(
                        activeRoute = raw,
                        variants = variants,
                        selectedVariantKey = firstVariant.key
                    )
                }

                loadVariantInternal(firstVariant)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingRoute = false,
                        isRefreshingEta = false,
                        errorMessage = "暫時未能連接九巴伺服器，請稍後再試。（${e.localizedMessage ?: "網絡錯誤"}）"
                    )
                }
            }
        }
    }

    fun selectVariant(variant: RouteVariant) {
        if (_uiState.value.selectedVariantKey == variant.key && _uiState.value.routeData != null) {
            return
        }
        loadJob?.cancel()
        etaJob?.cancel()
        _uiState.update {
            it.copy(
                selectedVariantKey = variant.key,
                isLoadingRoute = true,
                isRefreshingEta = false,
                errorMessage = null,
                nearestStopSeq = null,
                nearestDistanceText = null,
                secondsToRefresh = AUTO_REFRESH_SECONDS
            )
        }

        loadJob = viewModelScope.launch {
            try {
                loadVariantInternal(variant)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoadingRoute = false,
                        isRefreshingEta = false,
                        errorMessage = "載入路線方向失敗，請稍後再試。"
                    )
                }
            }
        }
    }

    private suspend fun loadVariantInternal(variant: RouteVariant) {
        val base = repository.loadRouteBase(variant)
        val cachedLoc = _uiState.value.lastLocation
        val withDistances = if (cachedLoc != null) {
            applyDistances(base, cachedLoc).first
        } else {
            base
        }

        // Update destination override label inside variants list too if joint fallback clarified it (e.g. 上環（永吉街）)
        val updatedVariants = _uiState.value.variants.map { v ->
            if (v.key == withDistances.variant.key) withDistances.variant else v
        }

        _uiState.update {
            it.copy(
                variants = updatedVariants,
                routeData = withDistances,
                isLoadingRoute = false,
                isRefreshingEta = true,
                errorMessage = null
            )
        }

        val withEta = repository.refreshEtas(withDistances)
        _uiState.update { state ->
            // Guard against stale response if user switched variants
            if (state.selectedVariantKey != withEta.variant.key) {
                state
            } else {
                val nearest = state.lastLocation?.let { loc -> findNearestStop(withEta.stops, loc) }
                state.copy(
                    routeData = withEta,
                    isRefreshingEta = false,
                    secondsToRefresh = AUTO_REFRESH_SECONDS,
                    nearestStopSeq = if (state.nearestStopSeq != null) nearest?.first?.seq else null,
                    nearestDistanceText = if (state.nearestStopSeq != null) {
                        nearest?.second?.let { GeoUtils.formatDistance(it) }
                    } else null
                )
            }
        }
    }

    fun refreshEtasNow(showErrors: Boolean = true) {
        val current = _uiState.value.routeData ?: return
        if (_uiState.value.isLoadingRoute || _uiState.value.isRefreshingEta) return

        etaJob?.cancel()
        _uiState.update { it.copy(isRefreshingEta = true) }

        etaJob = viewModelScope.launch {
            try {
                val updated = repository.refreshEtas(current)
                _uiState.update { state ->
                    if (state.selectedVariantKey != updated.variant.key) {
                        state
                    } else {
                        state.copy(
                            routeData = updated,
                            isRefreshingEta = false,
                            secondsToRefresh = AUTO_REFRESH_SECONDS
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isRefreshingEta = false,
                        secondsToRefresh = AUTO_REFRESH_SECONDS
                    )
                }
                if (showErrors) {
                    _events.tryEmit(UiEvent.ShowMessage("更新到站時間失敗，請檢查網絡連線"))
                }
            }
        }
    }

    fun toggleFavorite(route: String? = null) {
        val target = (route ?: _uiState.value.activeRoute)?.trim()?.uppercase() ?: return
        val updated = store.toggleFavorite(target)
        val isNowFav = updated.contains(target)
        _uiState.update { it.copy(favorites = updated) }
        _events.tryEmit(
            UiEvent.ShowMessage(if (isNowFav) "已收藏路線 $target" else "已取消收藏路線 $target")
        )
    }

    fun locateNearestStop() {
        val currentData = _uiState.value.routeData
        if (currentData == null || currentData.stops.isEmpty()) {
            _events.tryEmit(UiEvent.ShowMessage("請先查詢一條路線"))
            return
        }

        val ctx = getApplication<Application>()
        if (!LocationHelper.isLocationEnabled(ctx)) {
            _events.tryEmit(UiEvent.ShowMessage("請先開啟手機定位功能（GPS）"))
            return
        }

        locateJob?.cancel()
        _uiState.update { it.copy(isLocating = true) }

        locateJob = viewModelScope.launch {
            try {
                val location = LocationHelper.getCurrentLocation(ctx)
                if (location == null) {
                    _uiState.update { it.copy(isLocating = false) }
                    _events.tryEmit(UiEvent.ShowMessage("未能取得目前位置，請到室外或稍後再試"))
                    return@launch
                }

                val latestData = _uiState.value.routeData ?: return@launch
                val (updatedData, nearestIndex) = applyDistances(latestData, location)
                val nearestStop = nearestIndex?.let { updatedData.stops.getOrNull(it) }
                val distText = nearestStop?.distanceMeters?.let { GeoUtils.formatDistance(it) }

                _uiState.update {
                    it.copy(
                        isLocating = false,
                        lastLocation = location,
                        routeData = updatedData,
                        nearestStopSeq = nearestStop?.seq,
                        nearestDistanceText = distText
                    )
                }

                if (nearestIndex != null && nearestStop != null && distText != null) {
                    _events.tryEmit(UiEvent.ScrollToStop(nearestIndex))
                    _events.tryEmit(UiEvent.ShowMessage("最近車站：${nearestStop.nameTc}（距離 $distText）"))
                } else {
                    _events.tryEmit(UiEvent.ShowMessage("未能在目前方向找到有效車站座標"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(isLocating = false) }
                _events.tryEmit(UiEvent.ShowMessage("定位時發生錯誤，請稍後再試"))
            }
        }
    }

    fun onLocationPermissionDenied() {
        _events.tryEmit(UiEvent.ShowMessage("未授予定位權限，未能搵最近車站"))
    }

    fun requestScrollToTimetable() {
        _events.tryEmit(UiEvent.ScrollToTimetable)
    }

    fun requestScrollToTop() {
        selectAllRouteInput()
        _events.tryEmit(UiEvent.ScrollToTopAndSelectInput)
    }

    private fun applyDistances(
        data: LoadedRouteData,
        location: Location
    ): Pair<LoadedRouteData, Int?> {
        var bestIdx: Int? = null
        var bestDist = Double.MAX_VALUE
        val updatedStops = data.stops.mapIndexed { idx, stop ->
            if (stop.lat == 0.0 && stop.lng == 0.0) {
                stop.copy(distanceMeters = null)
            } else {
                val d = GeoUtils.haversineMeters(location.latitude, location.longitude, stop.lat, stop.lng)
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = idx
                }
                stop.copy(distanceMeters = d)
            }
        }
        return data.copy(stops = updatedStops) to bestIdx
    }

    private fun findNearestStop(
        stops: List<hk.kmb.etatracker.data.RouteStopUi>,
        location: Location
    ): Pair<hk.kmb.etatracker.data.RouteStopUi, Double>? {
        return stops.mapNotNull { stop ->
            if (stop.lat == 0.0 && stop.lng == 0.0) null
            else stop to GeoUtils.haversineMeters(location.latitude, location.longitude, stop.lat, stop.lng)
        }.minByOrNull { it.second }
    }

    private fun startAutoRefreshLoop() {
        autoRefreshJob?.cancel()
        autoRefreshJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                val state = _uiState.value
                if (!state.isForeground || state.routeData == null || state.isLoadingRoute) {
                    continue
                }
                if (state.isRefreshingEta) continue
                val next = state.secondsToRefresh - 1
                if (next <= 0) {
                    refreshEtasNow(showErrors = false)
                    _uiState.update { it.copy(secondsToRefresh = AUTO_REFRESH_SECONDS) }
                } else {
                    _uiState.update { it.copy(secondsToRefresh = next) }
                }
            }
        }
    }

    companion object {
        const val AUTO_REFRESH_SECONDS = 30
        val QUICK_ROUTES = listOf("307", "74X", "E41", "73X", "271")
    }
}
