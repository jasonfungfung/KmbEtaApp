package hk.kmb.etatracker.data

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import hk.kmb.etatracker.util.TimetableFormatter
import java.io.Reader
import kotlin.math.abs

object RouteFareParser {

    fun parse(reader: Reader): RouteFareDataset {
        val holidays = mutableSetOf<String>()
        val serviceDayMap = mutableMapOf<String, List<Int>>()
        val kmbRoutes = mutableMapOf<String, MutableList<RouteFareEntry>>()

        JsonReader(reader).use { jr ->
            jr.beginObject()
            while (jr.hasNext()) {
                when (jr.nextName()) {
                    "holidays" -> {
                        if (jr.peek() == JsonToken.BEGIN_ARRAY) {
                            jr.beginArray()
                            while (jr.hasNext()) {
                                if (jr.peek() == JsonToken.STRING) {
                                    holidays.add(jr.nextString())
                                } else {
                                    jr.skipValue()
                                }
                            }
                            jr.endArray()
                        } else {
                            jr.skipValue()
                        }
                    }

                    "serviceDayMap" -> {
                        if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                            jr.beginObject()
                            while (jr.hasNext()) {
                                val dayKey = jr.nextName()
                                if (jr.peek() == JsonToken.BEGIN_ARRAY) {
                                    val flags = mutableListOf<Int>()
                                    jr.beginArray()
                                    while (jr.hasNext()) {
                                        flags.add(readIntFlexible(jr) ?: 0)
                                    }
                                    jr.endArray()
                                    serviceDayMap[dayKey] = flags
                                } else {
                                    jr.skipValue()
                                }
                            }
                            jr.endObject()
                        } else {
                            jr.skipValue()
                        }
                    }

                    "routeList" -> {
                        if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                            jr.beginObject()
                            while (jr.hasNext()) {
                                val key = jr.nextName()
                                if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                                    val entry = readRouteEntry(jr, key)
                                    if (entry != null &&
                                        (entry.co.contains("kmb") || entry.co.contains("lwb"))
                                    ) {
                                        val normRoute = entry.route.trim().uppercase()
                                        kmbRoutes.getOrPut(normRoute) { mutableListOf() }.add(entry)
                                    }
                                } else {
                                    jr.skipValue()
                                }
                            }
                            jr.endObject()
                        } else {
                            jr.skipValue()
                        }
                    }

                    else -> jr.skipValue()
                }
            }
            jr.endObject()
        }

        return RouteFareDataset(
            holidays = holidays,
            serviceDayMap = serviceDayMap,
            kmbRoutes = kmbRoutes
        )
    }

    private fun readRouteEntry(jr: JsonReader, key: String): RouteFareEntry? {
        var route = ""
        val co = mutableListOf<String>()
        var origZh = ""
        var destZh = ""
        val bound = mutableMapOf<String, String>()
        var serviceType = ""
        val fares = mutableListOf<String>()
        val freq = mutableMapOf<String, List<RawFreqSlot>>()
        val stopCounts = mutableMapOf<String, Int>()

        jr.beginObject()
        while (jr.hasNext()) {
            when (jr.nextName()) {
                "route" -> route = readStringFlexible(jr) ?: ""
                "co" -> {
                    if (jr.peek() == JsonToken.BEGIN_ARRAY) {
                        jr.beginArray()
                        while (jr.hasNext()) {
                            readStringFlexible(jr)?.lowercase()?.let { co.add(it) }
                        }
                        jr.endArray()
                    } else {
                        jr.skipValue()
                    }
                }

                "orig" -> origZh = readZhName(jr)
                "dest" -> destZh = readZhName(jr)
                "bound" -> {
                    if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                        jr.beginObject()
                        while (jr.hasNext()) {
                            val op = jr.nextName().lowercase()
                            val b = readStringFlexible(jr)
                            if (!b.isNullOrBlank()) bound[op] = b.uppercase()
                        }
                        jr.endObject()
                    } else {
                        jr.skipValue()
                    }
                }

                "serviceType" -> serviceType = readStringFlexible(jr) ?: ""
                "fares" -> {
                    if (jr.peek() == JsonToken.BEGIN_ARRAY) {
                        jr.beginArray()
                        while (jr.hasNext()) {
                            readStringFlexible(jr)?.let { fares.add(it) }
                        }
                        jr.endArray()
                    } else {
                        jr.skipValue()
                    }
                }

                "freq" -> {
                    if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                        jr.beginObject()
                        while (jr.hasNext()) {
                            val dayKey = jr.nextName()
                            if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                                val slots = mutableListOf<RawFreqSlot>()
                                jr.beginObject()
                                while (jr.hasNext()) {
                                    val startHhMm = jr.nextName()
                                    when (jr.peek()) {
                                        JsonToken.NULL -> {
                                            jr.nextNull()
                                            slots.add(RawFreqSlot(startHhMm, null, null))
                                        }

                                        JsonToken.BEGIN_ARRAY -> {
                                            jr.beginArray()
                                            val endHhMm = if (jr.hasNext()) readStringFlexible(jr) else null
                                            val intervalSec = if (jr.hasNext()) readIntFlexible(jr) else null
                                            while (jr.hasNext()) jr.skipValue()
                                            jr.endArray()
                                            slots.add(RawFreqSlot(startHhMm, endHhMm, intervalSec))
                                        }

                                        else -> jr.skipValue()
                                    }
                                }
                                jr.endObject()
                                if (slots.isNotEmpty()) freq[dayKey] = slots
                            } else {
                                jr.skipValue()
                            }
                        }
                        jr.endObject()
                    } else {
                        jr.skipValue()
                    }
                }

                "stops" -> {
                    if (jr.peek() == JsonToken.BEGIN_OBJECT) {
                        jr.beginObject()
                        while (jr.hasNext()) {
                            val op = jr.nextName().lowercase()
                            if (jr.peek() == JsonToken.BEGIN_ARRAY) {
                                var count = 0
                                jr.beginArray()
                                while (jr.hasNext()) {
                                    jr.skipValue()
                                    count++
                                }
                                jr.endArray()
                                stopCounts[op] = count
                            } else {
                                jr.skipValue()
                            }
                        }
                        jr.endObject()
                    } else {
                        jr.skipValue()
                    }
                }

                else -> jr.skipValue()
            }
        }
        jr.endObject()

        if (route.isBlank()) return null
        return RouteFareEntry(
            key = key,
            route = route,
            co = co,
            origZh = origZh,
            destZh = destZh,
            bound = bound,
            serviceType = serviceType,
            fares = fares,
            freq = freq,
            stopCounts = stopCounts
        )
    }

    private fun readZhName(jr: JsonReader): String {
        if (jr.peek() != JsonToken.BEGIN_OBJECT) {
            jr.skipValue()
            return ""
        }
        var zh = ""
        jr.beginObject()
        while (jr.hasNext()) {
            val lang = jr.nextName()
            if (lang == "zh") {
                zh = readStringFlexible(jr) ?: ""
            } else {
                jr.skipValue()
            }
        }
        jr.endObject()
        return zh
    }

    private fun readStringFlexible(jr: JsonReader): String? {
        return when (jr.peek()) {
            JsonToken.STRING -> jr.nextString()
            JsonToken.NUMBER -> jr.nextString()
            JsonToken.NULL -> {
                jr.nextNull()
                null
            }
            else -> {
                jr.skipValue()
                null
            }
        }
    }

    private fun readIntFlexible(jr: JsonReader): Int? {
        return when (jr.peek()) {
            JsonToken.NUMBER -> runCatching { jr.nextInt() }.getOrNull()
            JsonToken.STRING -> jr.nextString().trim().toIntOrNull()
            JsonToken.NULL -> {
                jr.nextNull()
                null
            }
            else -> {
                jr.skipValue()
                null
            }
        }
    }

    fun resolveForVariant(
        dataset: RouteFareDataset,
        variant: RouteVariant,
        kmbStopCount: Int
    ): ResolvedFareAndTimetable {
        val entries = dataset.kmbRoutes[variant.route.uppercase()].orEmpty()
        if (entries.isEmpty()) {
            return ResolvedFareAndTimetable(null, emptyList(), emptyList())
        }

        val targetBound = variant.bound.uppercase()
        val exact = entries.firstOrNull { entry ->
            entry.bound["kmb"] == targetBound && entry.serviceType == variant.serviceType
        } ?: entries.firstOrNull { entry ->
            entry.bound["kmb"] == targetBound &&
                entry.stopCounts["kmb"] == kmbStopCount
        }

        var chosenFreq = exact?.freq.orEmpty()
        var chosenFares = exact?.fares.orEmpty()
        var fromJointFallback = false
        var destNote: String? = null

        // For joint routes (e.g., 307 service_type 3 -> Sheung Wan / Wing Kut St),
        // KMB's individual record often has empty freq/fares while the combined kmb+ctb entry holds them.
        if (chosenFreq.isEmpty() || chosenFares.isEmpty()) {
            val fallback = findBestFallback(entries, variant, kmbStopCount, exact)
            if (fallback != null) {
                if (chosenFreq.isEmpty() && fallback.freq.isNotEmpty()) {
                    chosenFreq = fallback.freq
                    fromJointFallback = fallback.co.contains("ctb")
                }
                if (chosenFares.isEmpty() && fallback.fares.isNotEmpty()) {
                    chosenFares = fallback.fares
                    if (fallback.co.contains("ctb")) fromJointFallback = true
                }
                if (fallback.destZh.isNotBlank() &&
                    variant.destTc.isNotBlank() &&
                    fallback.destZh != variant.destTc &&
                    fallback.destZh.contains("永吉街") &&
                    variant.destTc.contains("上環")
                ) {
                    destNote = "上環（永吉街）"
                }
            }
        }

        val validFares = chosenFares.filter { it.isNotBlank() }
        val fullFare = validFares.firstOrNull()
        val groups = TimetableFormatter.buildGroups(
            freqByDayKey = chosenFreq,
            serviceDayMap = dataset.serviceDayMap,
            holidays = dataset.holidays
        )

        return ResolvedFareAndTimetable(
            fullFare = fullFare,
            stopFares = chosenFares,
            timetableGroups = groups,
            destNote = destNote,
            fromJointRecord = fromJointFallback
        )
    }

    private fun findBestFallback(
        entries: List<RouteFareEntry>,
        variant: RouteVariant,
        kmbStopCount: Int,
        exclude: RouteFareEntry?
    ): RouteFareEntry? {
        val targetBound = variant.bound.uppercase()
        val candidates = entries.filter { entry ->
            entry !== exclude &&
                (entry.freq.isNotEmpty() || entry.fares.isNotEmpty()) &&
                (entry.bound["kmb"] == targetBound || entry.bound["ctb"] == targetBound)
        }
        if (candidates.isEmpty()) return null

        val scored = candidates.mapNotNull { entry ->
            val bestCountDiff = entry.stopCounts.values
                .minOfOrNull { abs(it - kmbStopCount) } ?: 99
            if (bestCountDiff > 2) return@mapNotNull null

            var score = 0
            if (bestCountDiff == 0) score += 100 else score += (40 - bestCountDiff * 15)
            if (entry.co.contains("kmb") && entry.co.contains("ctb")) score += 50
            if (entry.destZh.contains(variant.destTc) || variant.destTc.contains(entry.destZh)) {
                score += 30
            }
            if (variant.destTc.contains("上環") &&
                (entry.destZh.contains("永吉街") || entry.key.contains("Wing Kut", ignoreCase = true))
            ) {
                score += 35
            }
            if (entry.freq.isNotEmpty()) score += 10
            if (entry.fares.isNotEmpty()) score += 10
            entry to score
        }

        return scored.maxByOrNull { it.second }?.takeIf { it.second >= 80 }?.first
    }
}
