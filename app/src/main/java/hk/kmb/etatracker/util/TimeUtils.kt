package hk.kmb.etatracker.util

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object TimeUtils {
    val HK_ZONE: ZoneId = ZoneId.of("Asia/Hong_Kong")
    private val TIME_HH_MM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    private val TIME_HH_MM_SS: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val DATE_YYYY_MM_DD: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    fun parseEtaEpochMillis(isoString: String?): Long? {
        if (isoString.isNullOrBlank()) return null
        return runCatching {
            OffsetDateTime.parse(isoString.trim()).toInstant().toEpochMilli()
        }.getOrNull()
    }

    fun formatClock(epochMillis: Long): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(HK_ZONE)
            .format(TIME_HH_MM)
    }

    fun formatNowTimestamp(epochMillis: Long = System.currentTimeMillis()): String {
        return Instant.ofEpochMilli(epochMillis)
            .atZone(HK_ZONE)
            .format(TIME_HH_MM_SS)
    }

    fun minutesUntil(etaEpochMillis: Long, nowEpochMillis: Long = System.currentTimeMillis()): Long {
        val diffSec = Duration.between(
            Instant.ofEpochMilli(nowEpochMillis),
            Instant.ofEpochMilli(etaEpochMillis)
        ).seconds
        if (diffSec <= 30) return 0L
        return (diffSec + 30) / 60
    }

    fun nowInHongKong(): ZonedDateTime = ZonedDateTime.now(HK_ZONE)

    fun formatHkDateKey(zdt: ZonedDateTime): String = zdt.format(DATE_YYYY_MM_DD)

    fun parseHhMmToMinutes(hhmm: String): Int? {
        val clean = hhmm.trim()
        if (clean.length != 4 || !clean.all { it.isDigit() }) return null
        val h = clean.substring(0, 2).toIntOrNull() ?: return null
        val m = clean.substring(2, 4).toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun formatHhMm(hhmm: String): String {
        val clean = hhmm.trim()
        if (clean.length != 4 || !clean.all { it.isDigit() }) return hhmm
        val h = clean.substring(0, 2).toIntOrNull() ?: return hhmm
        val m = clean.substring(2, 4)
        return String.format("%02d:%s", h, m)
    }
}
