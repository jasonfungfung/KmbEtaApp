package hk.kmb.etatracker.data

import android.content.Context
import hk.kmb.etatracker.util.GeoUtils
import hk.kmb.etatracker.util.TimeUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

class BusRepository(
    context: Context,
    private val api: BusApiService = BusApiService()
) {
    private val appContext = context.applicationContext
    private val cacheDir = appContext.filesDir

    private val routesMutex = Mutex()
    private val stopsMutex = Mutex()
    private val routeFareMutex = Mutex()

    @Volatile
    private var cachedRoutes: List<RouteVariant>? = null

    @Volatile
    private var cachedKmbStops: Map<String, KmbStopInfo>? = null

    @Volatile
    private var cachedRouteFare: RouteFareDataset? = null

    private val cachedCtbStops = ConcurrentHashMap<String, CtbStopInfo>()

    suspend fun getRouteVariants(routeInput: String): List<RouteVariant> = withContext(Dispatchers.IO) {
        val target = routeInput.trim().uppercase()
        if (target.isEmpty()) return@withContext emptyList()
        val all = loadAllKmbRoutes()
        all.filter { it.route.equals(target, ignoreCase = true) }
            .sortedWith(
                compareBy<RouteVariant>(
                    { if (it.bound == "O") 0 else 1 },
                    { it.serviceType.toIntOrNull() ?: 99 }
                )
            )
    }

    suspend fun loadRouteBase(variant: RouteVariant): LoadedRouteData = withContext(Dispatchers.IO) {
        val stopMap = loadAllKmbStops()

        val kmbRouteStopDeferred = async {
            fetchKmbRouteStops(variant.route, variant.directionPath, variant.serviceType)
        }
        val ctbPairDeferred = async {
            runCatching {
                fetchCtbStopsForRoute(variant.route, variant.directionPath)
            }
        }
        val routeFareDeferred = async {
            runCatching { loadRouteFareDataset() }.getOrNull()
        }

        val kmbSeqStops = kmbRouteStopDeferred.await()
        if (kmbSeqStops.isEmpty()) {
            throw IllegalStateException("搵唔到路線 ${variant.route} 嘅車站資料")
        }

        val ctbResult = ctbPairDeferred.await()
        var ctbWarning: String? = null
        val ctbStops: List<CtbStopInfo> = ctbResult.getOrElse {
            ctbWarning = "城巴資料暫時未能取得，只顯示九巴"
            emptyList()
        }

        // Pair each KMB stop with nearest CTB stop within 200m
        val paired = kmbSeqStops.mapIndexed { idx, (seq, stopId) ->
            val info = stopMap[stopId] ?: KmbStopInfo(stopId, "未知車站", "", 0.0, 0.0)
            val matchedCtb = if (ctbStops.isNotEmpty() && info.lat != 0.0 && info.lng != 0.0) {
                ctbStops.mapNotNull { ctb ->
                    val d = GeoUtils.haversineMeters(info.lat, info.lng, ctb.lat, ctb.lng)
                    if (d <= CTB_MATCH_RADIUS_METERS) ctb to d else null
                }.minByOrNull { it.second }?.first
            } else {
                null
            }

            RouteStopUi(
                seq = seq,
                kmbStopId = stopId,
                ctbStopId = matchedCtb?.stopId,
                nameTc = info.nameTc,
                lat = info.lat,
                lng = info.lng,
                fare = null,
                isLastStop = idx == kmbSeqStops.lastIndex
            )
        }

        val matchedCount = paired.count { it.ctbStopId != null }
        val isJointRoute = matchedCount > 0 || (ctbStops.isNotEmpty())

        // Resolve timetable & fares
        val dataset = routeFareDeferred.await()
        val resolved = dataset?.let {
            RouteFareParser.resolveForVariant(it, variant, paired.size)
        }

        val updatedVariant = if (!resolved?.destNote.isNullOrBlank()) {
            variant.copy(destDisplayOverride = resolved?.destNote)
        } else {
            variant
        }

        val stopsWithFares = paired.mapIndexed { idx, stop ->
            val rawFare = resolved?.stopFares?.getOrNull(idx)?.takeIf { it.isNotBlank() }
            stop.copy(fare = if (stop.isLastStop) null else rawFare)
        }

        LoadedRouteData(
            variant = updatedVariant,
            stops = stopsWithFares,
            isJointRoute = isJointRoute,
            ctbMatchedCount = matchedCount,
            ctbWarning = ctbWarning,
            fullFare = resolved?.fullFare,
            timetableGroups = resolved?.timetableGroups.orEmpty(),
            timetableFromJointRecord = resolved?.fromJointRecord ?: false,
            lastUpdatedText = ""
        )
    }

    suspend fun refreshEtas(data: LoadedRouteData): LoadedRouteData = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(8)
        val nowMillis = System.currentTimeMillis()
        var anyCtbFailed = false

        val updatedStops = coroutineScope {
            data.stops.map { stop ->
                async {
                    val kmbDeferred = async {
                        semaphore.withPermit {
                            fetchKmbStopEtas(
                                stopId = stop.kmbStopId,
                                route = data.variant.route,
                                targetBound = data.variant.bound,
                                serviceType = data.variant.serviceType,
                                nowMillis = nowMillis
                            )
                        }
                    }

                    val ctbDeferred = if (stop.ctbStopId != null) {
                        async {
                            semaphore.withPermit {
                                fetchCtbStopEtas(
                                    stopId = stop.ctbStopId,
                                    route = data.variant.route,
                                    targetBound = data.variant.bound,
                                    nowMillis = nowMillis
                                )
                            }
                        }
                    } else null

                    val kmbOutcome = kmbDeferred.await()
                    val ctbOutcome = ctbDeferred?.await()
                    if (ctbOutcome != null && ctbOutcome.isFailure) {
                        anyCtbFailed = true
                    }

                    val kmbEtas = kmbOutcome.getOrNull()?.first.orEmpty()
                    val kmbNote = kmbOutcome.getOrNull()?.second
                    val ctbEtas = ctbOutcome?.getOrNull().orEmpty()

                    val merged = (kmbEtas + ctbEtas)
                        .sortedBy { it.epochMillis }
                        .take(3)

                    val note = when {
                        merged.isNotEmpty() -> null
                        !kmbNote.isNullOrBlank() -> kmbNote
                        kmbOutcome.isFailure -> "暫未能取得九巴到站時間"
                        else -> "暫無班次資料"
                    }

                    stop.copy(etas = merged, statusNote = note)
                }
            }.awaitAll()
        }

        val warning = when {
            anyCtbFailed -> "城巴資料暫時未能取得，只顯示九巴"
            data.ctbWarning != null -> data.ctbWarning
            else -> null
        }

        data.copy(
            stops = updatedStops,
            ctbWarning = warning,
            lastUpdatedText = TimeUtils.formatNowTimestamp(nowMillis)
        )
    }

    suspend fun prefetchRouteFareIfNeeded() {
        withContext(Dispatchers.IO) {
            runCatching { loadRouteFareDataset() }
        }
    }

    private suspend fun loadAllKmbRoutes(): List<RouteVariant> = routesMutex.withLock {
        cachedRoutes?.let { return it }

        val cacheFile = File(cacheDir, "kmb_routes.json")
        val json = try {
            val fresh = api.fetchJson(BusApiService.KMB_ROUTE_LIST)
            runCatching { cacheFile.writeText(fresh) }
            fresh
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (cacheFile.exists()) cacheFile.readText() else throw e
        }

        val parsed = parseKmbRoutes(json)
        cachedRoutes = parsed
        return parsed
    }

    private suspend fun loadAllKmbStops(): Map<String, KmbStopInfo> = stopsMutex.withLock {
        cachedKmbStops?.let { return it }

        val cacheFile = File(cacheDir, "kmb_stops.json")
        val isFresh = cacheFile.exists() &&
            (System.currentTimeMillis() - cacheFile.lastModified() < CACHE_TTL_MS)

        val json = if (isFresh) {
            cacheFile.readText()
        } else {
            try {
                val fresh = api.fetchJson(BusApiService.KMB_STOP_LIST)
                runCatching { cacheFile.writeText(fresh) }
                fresh
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (cacheFile.exists()) cacheFile.readText() else throw e
            }
        }

        val parsed = parseKmbStops(json)
        cachedKmbStops = parsed
        return parsed
    }

    private suspend fun loadRouteFareDataset(): RouteFareDataset = routeFareMutex.withLock {
        cachedRouteFare?.let { return it }

        val cacheFile = File(cacheDir, "routeFareList.min.json")
        val isFresh = cacheFile.exists() &&
            cacheFile.length() > 100_000 &&
            (System.currentTimeMillis() - cacheFile.lastModified() < CACHE_TTL_MS)

        if (!isFresh) {
            try {
                val bytes = api.downloadToBytes(BusApiService.ROUTE_FARE_LIST)
                if (bytes.size > 100_000) {
                    cacheFile.writeBytes(bytes)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!cacheFile.exists()) throw e
            }
        }

        val parsed = cacheFile.inputStream().use { ins ->
            RouteFareParser.parse(InputStreamReader(ins, StandardCharsets.UTF_8))
        }
        cachedRouteFare = parsed
        return parsed
    }

    private fun parseKmbRoutes(json: String): List<RouteVariant> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    RouteVariant(
                        route = obj.optString("route").trim().uppercase(),
                        bound = obj.optString("bound").trim().uppercase(),
                        serviceType = obj.optString("service_type").trim(),
                        origTc = obj.optString("orig_tc").trim(),
                        destTc = obj.optString("dest_tc").trim(),
                        origEn = obj.optString("orig_en").trim(),
                        destEn = obj.optString("dest_en").trim()
                    )
                )
            }
        }
    }

    private fun parseKmbStops(json: String): Map<String, KmbStopInfo> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("data") ?: return emptyMap()
        val map = HashMap<String, KmbStopInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("stop").trim()
            if (id.isEmpty()) continue
            map[id] = KmbStopInfo(
                stopId = id,
                nameTc = obj.optString("name_tc").trim(),
                nameEn = obj.optString("name_en").trim(),
                lat = obj.optString("lat").toDoubleOrNull() ?: 0.0,
                lng = obj.optString("long").toDoubleOrNull() ?: 0.0
            )
        }
        return map
    }

    private fun fetchKmbRouteStops(
        route: String,
        directionPath: String,
        serviceType: String
    ): List<Pair<Int, String>> {
        val json = api.fetchJson(BusApiService.kmbRouteStopUrl(route, directionPath, serviceType))
        val arr = JSONObject(json).optJSONArray("data") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val seq = obj.optString("seq").toIntOrNull() ?: (i + 1)
                val stopId = obj.optString("stop").trim()
                if (stopId.isNotEmpty()) add(seq to stopId)
            }
        }.sortedBy { it.first }
    }

    private suspend fun fetchCtbStopsForRoute(
        route: String,
        directionPath: String
    ): List<CtbStopInfo> = coroutineScope {
        val json = api.fetchJson(BusApiService.ctbRouteStopUrl(route, directionPath), timeoutSeconds = 8)
        val arr = JSONObject(json).optJSONArray("data") ?: return@coroutineScope emptyList()
        val stopIds = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val stopId = obj.optString("stop").trim()
                if (stopId.isNotEmpty()) add(stopId)
            }
        }
        if (stopIds.isEmpty()) return@coroutineScope emptyList()

        val semaphore = Semaphore(6)
        stopIds.map { stopId ->
            async {
                cachedCtbStops[stopId]?.let { return@async it }
                semaphore.withPermit {
                    runCatching {
                        val stopJson = api.fetchJson(BusApiService.ctbStopUrl(stopId), timeoutSeconds = 8)
                        val data = JSONObject(stopJson).optJSONObject("data") ?: return@runCatching null
                        val info = CtbStopInfo(
                            stopId = stopId,
                            nameTc = data.optString("name_tc").trim(),
                            lat = data.optString("lat").toDoubleOrNull() ?: 0.0,
                            lng = data.optString("long").toDoubleOrNull() ?: 0.0
                        )
                        if (info.lat != 0.0 && info.lng != 0.0) {
                            cachedCtbStops[stopId] = info
                            info
                        } else null
                    }.getOrNull()
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun fetchKmbStopEtas(
        stopId: String,
        route: String,
        targetBound: String,
        serviceType: String,
        nowMillis: Long
    ): Result<Pair<List<EtaEntry>, String?>> = runCatching {
        val json = api.fetchJson(BusApiService.kmbEtaUrl(stopId, route, serviceType), timeoutSeconds = 8)
        val arr = JSONObject(json).optJSONArray("data") ?: return@runCatching emptyList<EtaEntry>() to null
        val targetServiceInt = serviceType.toIntOrNull()
        val etas = mutableListOf<EtaEntry>()
        var firstRemark: String? = null

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val dir = obj.optString("dir").trim().uppercase()
            if (dir != targetBound) continue
            val stRaw = obj.opt("service_type")
            val stInt = when (stRaw) {
                is Number -> stRaw.toInt()
                is String -> stRaw.trim().toIntOrNull()
                else -> null
            }
            if (targetServiceInt != null && stInt != null && stInt != targetServiceInt) continue

            val rmkTc = obj.optString("rmk_tc").trim()
            val etaStr = if (obj.isNull("eta")) "" else obj.optString("eta").trim()
            val epoch = TimeUtils.parseEtaEpochMillis(etaStr)
            if (epoch == null) {
                if (firstRemark.isNullOrBlank() && rmkTc.isNotBlank()) {
                    firstRemark = rmkTc
                }
                continue
            }
            // Drop buses that already departed more than 60 seconds ago
            if (epoch < nowMillis - 60_000L) continue

            etas.add(
                EtaEntry(
                    operator = BusOperator.KMB,
                    epochMillis = epoch,
                    minutes = TimeUtils.minutesUntil(epoch, nowMillis),
                    clockTime = TimeUtils.formatClock(epoch),
                    remark = rmkTc
                )
            )
        }
        etas.sortedBy { it.epochMillis } to firstRemark
    }.onFailure { if (it is CancellationException) throw it }

    private fun fetchCtbStopEtas(
        stopId: String,
        route: String,
        targetBound: String,
        nowMillis: Long
    ): Result<List<EtaEntry>> = runCatching {
        val json = api.fetchJson(BusApiService.ctbEtaUrl(stopId, route), timeoutSeconds = 8)
        val arr = JSONObject(json).optJSONArray("data") ?: return@runCatching emptyList()
        val etas = mutableListOf<EtaEntry>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val dir = obj.optString("dir").trim().uppercase()
            if (dir != targetBound) continue

            val rmkTc = obj.optString("rmk_tc").trim()
            val rmkEn = obj.optString("rmk_en").trim()
            val etaStr = if (obj.isNull("eta")) "" else obj.optString("eta").trim()

            // Skip CTB placeholder entries where eta is empty or remark indicates KMB cycle
            if (etaStr.isEmpty()) continue
            if (rmkTc.contains("九巴時段") || rmkEn.contains("KMB", ignoreCase = true)) continue

            val epoch = TimeUtils.parseEtaEpochMillis(etaStr) ?: continue
            if (epoch < nowMillis - 60_000L) continue

            etas.add(
                EtaEntry(
                    operator = BusOperator.CTB,
                    epochMillis = epoch,
                    minutes = TimeUtils.minutesUntil(epoch, nowMillis),
                    clockTime = TimeUtils.formatClock(epoch),
                    remark = rmkTc
                )
            )
        }
        etas.sortedBy { it.epochMillis }
    }.onFailure { if (it is CancellationException) throw it }

    companion object {
        private const val CTB_MATCH_RADIUS_METERS = 200.0
        private const val CACHE_TTL_MS = 24 * 60 * 60 * 1000L
    }
}
