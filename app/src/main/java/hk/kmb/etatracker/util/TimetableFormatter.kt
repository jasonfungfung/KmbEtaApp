package hk.kmb.etatracker.util

import hk.kmb.etatracker.data.RawFreqSlot
import hk.kmb.etatracker.data.TimetableGroup
import hk.kmb.etatracker.data.TimetableSlotUi
import java.time.DayOfWeek

object TimetableFormatter {

    fun buildGroups(
        freqByDayKey: Map<String, List<RawFreqSlot>>,
        serviceDayMap: Map<String, List<Int>>,
        holidays: Set<String>
    ): List<TimetableGroup> {
        if (freqByDayKey.isEmpty()) return emptyList()

        val now = TimeUtils.nowInHongKong()
        val todayDateKey = TimeUtils.formatHkDateKey(now)
        val isTodayHoliday = holidays.contains(todayDateKey)
        val todayDayIndex = when (now.dayOfWeek) {
            DayOfWeek.SUNDAY -> 0
            DayOfWeek.MONDAY -> 1
            DayOfWeek.TUESDAY -> 2
            DayOfWeek.WEDNESDAY -> 3
            DayOfWeek.THURSDAY -> 4
            DayOfWeek.FRIDAY -> 5
            DayOfWeek.SATURDAY -> 6
            else -> 1
        }
        // In Hong Kong public holidays generally run on Sunday/PH timetable (index 0)
        val effectiveDayIndex = if (isTodayHoliday) 0 else todayDayIndex
        val nowMinutes = now.hour * 60 + now.minute

        val groups = freqByDayKey.mapNotNull { (dayKey, rawSlots) ->
            if (rawSlots.isEmpty()) return@mapNotNull null

            val flags = serviceDayMap[dayKey] ?: inferDefaultFlags(dayKey)
            val (title, sortOrder) = describeServiceDay(flags, dayKey)
            val isToday = flags.size >= 7 && flags[effectiveDayIndex] == 1

            val sorted = rawSlots.sortedBy { TimeUtils.parseHhMmToMinutes(it.startHhMm) ?: 9999 }
            val firstBus = TimeUtils.formatHhMm(sorted.first().startHhMm)
            val lastSlot = sorted.last()
            val lastBus = TimeUtils.formatHhMm(lastSlot.endHhMm ?: lastSlot.startHhMm)

            val allFixed = sorted.all { it.intervalSeconds == null || it.endHhMm == null }
            if (allFixed) {
                val fixedTimes = sorted.map { TimeUtils.formatHhMm(it.startHhMm) }
                val fixedSlot = TimetableSlotUi(
                    timeRange = if (fixedTimes.size == 1) fixedTimes.first() else "$firstBus - $lastBus",
                    frequencyLabel = "固定班次（共 ${fixedTimes.size} 班）",
                    startMinutes = TimeUtils.parseHhMmToMinutes(sorted.first().startHhMm) ?: 0,
                    endMinutes = TimeUtils.parseHhMmToMinutes(lastSlot.startHhMm) ?: 0,
                    isCurrent = isToday && sorted.any {
                        val depMin = TimeUtils.parseHhMmToMinutes(it.startHhMm) ?: -999
                        kotlin.math.abs(depMin - nowMinutes) <= 15
                    }
                )
                return@mapNotNull TimetableGroup(
                    dayKey = dayKey,
                    title = title,
                    sortOrder = sortOrder,
                    firstBus = firstBus,
                    lastBus = lastBus,
                    isToday = isToday,
                    slots = listOf(fixedSlot),
                    fixedDepartures = fixedTimes
                )
            }

            val intervalSlots = sorted.filter { it.endHhMm != null && it.intervalSeconds != null && it.intervalSeconds > 0 }
            val fixedOnly = sorted.filter { it.endHhMm == null || it.intervalSeconds == null || it.intervalSeconds <= 0 }
                .map { TimeUtils.formatHhMm(it.startHhMm) }

            val mergedSlots = mergeSlots(intervalSlots, isToday, nowMinutes)

            TimetableGroup(
                dayKey = dayKey,
                title = title,
                sortOrder = sortOrder,
                firstBus = firstBus,
                lastBus = lastBus,
                isToday = isToday,
                slots = mergedSlots,
                fixedDepartures = fixedOnly
            )
        }

        return groups.sortedWith(compareBy({ it.sortOrder }, { it.title }))
    }

    private data class MutableRange(
        val startMin: Int,
        var endMin: Int,
        val startHhMm: String,
        var endHhMm: String,
        var minIntervalSec: Int,
        var maxIntervalSec: Int,
        val distinctIntervals: MutableSet<Int>
    )

    private fun mergeSlots(
        raw: List<RawFreqSlot>,
        isToday: Boolean,
        nowMinutes: Int
    ): List<TimetableSlotUi> {
        if (raw.isEmpty()) return emptyList()

        val ranges = mutableListOf<MutableRange>()

        for (slot in raw) {
            val startMin = TimeUtils.parseHhMmToMinutes(slot.startHhMm) ?: continue
            val endHhMm = slot.endHhMm ?: continue
            val endMinRaw = TimeUtils.parseHhMmToMinutes(endHhMm) ?: continue
            val endMin = if (endMinRaw < startMin) endMinRaw + 24 * 60 else endMinRaw
            val sec = slot.intervalSeconds ?: continue

            val prev = ranges.lastOrNull()
            if (prev != null && prev.endMin == startMin) {
                // Case 1: identical interval
                if (prev.minIntervalSec == sec && prev.maxIntervalSec == sec) {
                    prev.endMin = endMin
                    prev.endHhMm = endHhMm
                    continue
                }
                // Case 2: alternating narrow interval pair (e.g., 7/8 min or 12/15 min for short bursts)
                val newMin = minOf(prev.minIntervalSec, sec)
                val newMax = maxOf(prev.maxIntervalSec, sec)
                val candidateSet = prev.distinctIntervals + sec
                val slotDuration = endMin - startMin
                val prevDuration = prev.endMin - prev.startMin
                if (candidateSet.size <= 2 &&
                    (newMax - newMin) <= 300 &&
                    (slotDuration <= 30 || prevDuration <= 30)
                ) {
                    prev.endMin = endMin
                    prev.endHhMm = endHhMm
                    prev.minIntervalSec = newMin
                    prev.maxIntervalSec = newMax
                    prev.distinctIntervals.add(sec)
                    continue
                }
            }

            ranges.add(
                MutableRange(
                    startMin = startMin,
                    endMin = endMin,
                    startHhMm = slot.startHhMm,
                    endHhMm = endHhMm,
                    minIntervalSec = sec,
                    maxIntervalSec = sec,
                    distinctIntervals = mutableSetOf(sec)
                )
            )
        }

        // Second pass: merge adjacent ranges that ended up with same min/max interval
        val compacted = mutableListOf<MutableRange>()
        for (r in ranges) {
            val prev = compacted.lastOrNull()
            if (prev != null &&
                prev.endMin == r.startMin &&
                prev.minIntervalSec == r.minIntervalSec &&
                prev.maxIntervalSec == r.maxIntervalSec
            ) {
                prev.endMin = r.endMin
                prev.endHhMm = r.endHhMm
            } else {
                compacted.add(r)
            }
        }

        // Handle post-midnight check (e.g. 00:15 falls in 23:00-24:30)
        val effectiveNow = if (nowMinutes < 240 && compacted.any { it.endMin > 24 * 60 }) {
            nowMinutes + 24 * 60
        } else {
            nowMinutes
        }

        return compacted.map { r ->
            val minM = (r.minIntervalSec / 60.0).let { kotlin.math.round(it).toInt().coerceAtLeast(1) }
            val maxM = (r.maxIntervalSec / 60.0).let { kotlin.math.round(it).toInt().coerceAtLeast(1) }
            val freqText = if (minM == maxM) {
                "每 $minM 分鐘"
            } else {
                "每 $minM–$maxM 分鐘"
            }
            val isCurrent = isToday && (
                (nowMinutes >= r.startMin && nowMinutes < r.endMin) ||
                    (effectiveNow >= r.startMin && effectiveNow < r.endMin)
                )

            TimetableSlotUi(
                timeRange = "${TimeUtils.formatHhMm(r.startHhMm)} – ${TimeUtils.formatHhMm(r.endHhMm)}",
                frequencyLabel = freqText,
                startMinutes = r.startMin,
                endMinutes = r.endMin,
                isCurrent = isCurrent
            )
        }
    }

    private fun inferDefaultFlags(dayKey: String): List<Int> {
        return when (dayKey) {
            "287", "31" -> listOf(0, 1, 1, 1, 1, 1, 0)
            "288", "32" -> listOf(0, 0, 0, 0, 0, 0, 1)
            "448", "64" -> listOf(1, 0, 0, 0, 0, 0, 0)
            "127" -> listOf(1, 1, 1, 1, 1, 1, 1)
            else -> listOf(0, 1, 1, 1, 1, 1, 0)
        }
    }

    private fun describeServiceDay(flags: List<Int>, dayKey: String): Pair<String, Int> {
        if (flags.size < 7) return "服務日 ($dayKey)" to 99
        val f = flags.take(7)
        return when (f) {
            listOf(0, 1, 1, 1, 1, 1, 0) -> "平日（星期一至五）" to 1
            listOf(0, 0, 0, 0, 0, 0, 1) -> "星期六" to 2
            listOf(1, 0, 0, 0, 0, 0, 0) -> "星期日及公眾假期" to 3
            listOf(0, 1, 1, 1, 1, 1, 1) -> "星期一至六" to 1
            listOf(1, 1, 1, 1, 1, 1, 1) -> "每日" to 0
            listOf(1, 0, 0, 0, 0, 0, 1) -> "星期六、日及公眾假期" to 2
            else -> {
                val names = listOf("日", "一", "二", "三", "四", "五", "六")
                val active = f.indices.filter { f[it] == 1 }.map { names[it] }
                val label = if (active.isEmpty()) "特別服務日" else "星期" + active.joinToString("、")
                label to 4
            }
        }
    }
}
