package cc.kate0115.solilo.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val dayHeadingFormatter = DateTimeFormatter.ofPattern("yyyy年MM月dd日 EEEE")
private val dayKeyFormatter = DateTimeFormatter.ISO_LOCAL_DATE

fun getLocalDayKey(isoTimestamp: String, zoneId: ZoneId = ZoneId.systemDefault()): String {
  return runCatching {
    Instant.parse(isoTimestamp).atZone(zoneId).toLocalDate().format(dayKeyFormatter)
  }.getOrDefault(isoTimestamp.take(10))
}

fun formatDayHeading(isoTimestamp: String, zoneId: ZoneId = ZoneId.systemDefault()): String {
  return runCatching {
    val date = Instant.parse(isoTimestamp).atZone(zoneId).toLocalDate()
    val today = LocalDate.now(zoneId)
    when (date) {
      today -> "今天 · ${date.format(DateTimeFormatter.ofPattern("MM月dd日"))}"
      today.minusDays(1) -> "昨天 · ${date.format(DateTimeFormatter.ofPattern("MM月dd日"))}"
      else -> date.format(dayHeadingFormatter)
    }
  }.getOrDefault(isoTimestamp.take(10))
}

fun formatTimeOfDay(isoTimestamp: String, zoneId: ZoneId = ZoneId.systemDefault()): String {
  return runCatching {
    Instant.parse(isoTimestamp).atZone(zoneId).format(timeFormatter)
  }.getOrDefault(isoTimestamp)
}
