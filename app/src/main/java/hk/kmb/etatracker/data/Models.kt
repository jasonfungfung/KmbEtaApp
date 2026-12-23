package hk.kmb.etatracker.data

enum class BusOperator(val label: String) {
    KMB("九巴"),
    CTB("城巴")
}

data class RouteVariant(
    val route: String,
    val bound: String, // "O" or "I"
    val serviceType: String, // "1", "2", "3"...
    val origTc: String,
    val destTc: String,
    val origEn: String,
    val destEn: String,
    val destDisplayOverride: String? = null
) {
    val directionPath: String
        get() = if (bound == "O") "outbound" else "inbound"

    val isRegular: Boolean
        get() = serviceType == "1"

    val serviceLabel: String
        get() = if (isRegular) "常規班次" else "特別班次"

    val displayDest: String
        get() = destDisplayOverride ?: destTc

    val key: String
        get() = "${route}_${bound}_${serviceType}"
}

data class KmbStopInfo(
    val stopId: String,
    val nameTc: String,
    val nameEn: String,
    val lat: Double,
    val lng: Double
)

data class CtbStopInfo(
    val stopId: String,
    val nameTc: String,
    val lat: Double,
    val lng: Double
)

data class EtaEntry(
    val operator: BusOperator,
    val epochMillis: Long,
    val minutes: Long,
    val clockTime: String,
    val remark: String = ""
)

data class RouteStopUi(
    val seq: Int,
    val kmbStopId: String,
    val ctbStopId: String?,
    val nameTc: String,
    val lat: Double,
    val lng: Double,
    val fare: String?,
    val isLastStop: Boolean,
    val etas: List<EtaEntry> = emptyList(),
    val statusNote: String? = null,
    val distanceMeters: Double? = null
)

data class RawFreqSlot(
    val startHhMm: String,
    val endHhMm: String?, // null means fixed departure time
    val intervalSeconds: Int? // null means fixed departure time
)

data class RouteFareEntry(
    val key: String,
    val route: String,
    val co: List<String>,
    val origZh: String,
    val destZh: String,
    val bound: Map<String, String>,
    val serviceType: String,
    val fares: List<String>,
    val freq: Map<String, List<RawFreqSlot>>,
    val stopCounts: Map<String, Int>
)

data class RouteFareDataset(
    val holidays: Set<String>,
    val serviceDayMap: Map<String, List<Int>>,
    val kmbRoutes: Map<String, List<RouteFareEntry>> // route number -> entries
)

data class ResolvedFareAndTimetable(
    val fullFare: String?,
    val stopFares: List<String>,
    val timetableGroups: List<TimetableGroup>,
    val destNote: String? = null,
    val fromJointRecord: Boolean = false
)

data class TimetableSlotUi(
    val timeRange: String,
    val frequencyLabel: String,
    val startMinutes: Int,
    val endMinutes: Int,
    val isCurrent: Boolean
)

data class TimetableGroup(
    val dayKey: String,
    val title: String,
    val sortOrder: Int,
    val firstBus: String,
    val lastBus: String,
    val isToday: Boolean,
    val slots: List<TimetableSlotUi>,
    val fixedDepartures: List<String> = emptyList()
)

data class LoadedRouteData(
    val variant: RouteVariant,
    val stops: List<RouteStopUi>,
    val isJointRoute: Boolean,
    val ctbMatchedCount: Int,
    val ctbWarning: String? = null,
    val fullFare: String? = null,
    val timetableGroups: List<TimetableGroup> = emptyList(),
    val timetableFromJointRecord: Boolean = false,
    val lastUpdatedText: String = ""
)
