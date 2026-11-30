package app.udiya.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** 위치 한 점. ts는 초 단위로 자른 epoch 밀리초(시트에서 다시 읽어도 같은 값이 되게) */
data class Fix(val ts: Long, val lat: Double, val lon: Double, val acc: Float)

/** 하루 중 기록 시간대. 분 단위(0~1439). 시작 > 종료이면 자정을 넘기는 구간 */
data class TimeWindow(val startMin: Int, val endMin: Int) {
    val valid: Boolean get() = startMin in 0 until 1440 && endMin in 0 until 1440 && startMin != endMin

    fun contains(t: LocalTime): Boolean {
        if (!valid) return false
        val m = t.hour * 60 + t.minute
        return if (startMin < endMin) m in startMin until endMin else m >= startMin || m < endMin
    }

    /** now 이후 처음 오는 시작 또는 종료 시각 */
    fun nextBoundary(now: LocalDateTime): LocalDateTime? {
        if (!valid) return null
        return listOf(startMin, endMin).map { next(now, it) }.minOrNull()
    }

    fun nextStart(now: LocalDateTime): LocalDateTime? = if (valid) next(now, startMin) else null

    private fun next(now: LocalDateTime, min: Int): LocalDateTime {
        val today = now.toLocalDate().atTime(min / 60, min % 60)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    companion object {
        fun fmt(min: Int): String = String.format(Locale.US, "%02d:%02d", min / 60, min % 60)
    }
}

/** 시트 한 행: 날짜 | 시각 | 위도 | 경도 | 정확도(m) */
object SheetRows {
    val HEADER: List<Any> = listOf("날짜", "시각", "위도", "경도", "정확도(m)")
    private val TIME = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

    fun toRow(f: Fix, zone: ZoneId): List<Any> {
        val dt = Instant.ofEpochMilli(f.ts).atZone(zone).toLocalDateTime()
        return listOf(dt.toLocalDate().toString(), dt.toLocalTime().format(TIME), round6(f.lat), round6(f.lon), f.acc.roundToInt())
    }

    fun parse(row: List<Any?>, zone: ZoneId): Fix? = runCatching {
        val date = LocalDate.parse(row[0].toString().trim())
        val time = LocalTime.parse(row[1].toString().trim())
        val lat = row[2].toString().toDouble()
        val lon = row[3].toString().toDouble()
        val acc = row.getOrNull(4)?.toString()?.toFloatOrNull() ?: 0f
        require(lat in -90.0..90.0 && lon in -180.0..180.0)
        Fix(date.atTime(time).atZone(zone).toInstant().toEpochMilli(), lat, lon, acc)
    }.getOrNull()

    /** 시트 주소(공유 링크)나 ID만 넣어도 시트 ID를 꺼낸다 */
    fun sheetIdFrom(text: String): String? {
        val t = text.trim()
        Regex("/spreadsheets/d/([a-zA-Z0-9_-]{20,})").find(t)?.let { return it.groupValues[1] }
        return t.takeIf { Regex("[a-zA-Z0-9_-]{20,}").matches(it) }
    }

    /** 시트 제목: "어디야 위치기록" 또는 "어디야 위치기록 (이름)" */
    fun titleFor(base: String, kidName: String): String = if (kidName.isBlank()) base else "$base (${kidName.trim()})"

    /** 시트 제목 끝 괄호 안의 아이 이름(없으면 null) */
    fun kidNameFromTitle(title: String): String? =
        Regex("\\(([^()]+)\\)\\s*$").find(title)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    private fun round6(v: Double) = Math.round(v * 1e6) / 1e6
}
