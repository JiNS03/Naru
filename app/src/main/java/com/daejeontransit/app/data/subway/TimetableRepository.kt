package com.daejeontransit.app.data.subway

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime

/** 앱에 내장한 시간표와 공휴일 목록을 읽어 계산 결과를 돌려준다. 네트워크를 쓰지 않는다. */
class TimetableRepository(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private var file: TimetableFile? = null
    private var holidays: Set<LocalDate> = emptySet()

    private suspend fun load(): TimetableFile = mutex.withLock {
        file ?: withContext(Dispatchers.IO) {
            val tf = context.assets.open("subway_line1.json").use {
                json.decodeFromString<TimetableFile>(it.readBytes().decodeToString())
            }
            val hf = context.assets.open("holidays.json").use {
                json.decodeFromString<HolidayFile>(it.readBytes().decodeToString())
            }
            holidays = hf.dates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
            val missing = TimetableEngine.missingHolidayYears(holidays, LocalDate.now())
            if (missing.isNotEmpty()) Log.w(TAG, "holidays.json 에 ${missing.joinToString()}년 공휴일이 없어요. 갱신이 필요해요.")
            file = tf
            tf
        }
    }

    suspend fun stations(): List<String> = load().stations

    suspend fun isSample(): Boolean = load().isSample

    suspend fun version(): String = load().version

    /** 올해·내년 중 공휴일 정보가 없는 해. 화면 안내용. */
    suspend fun missingHolidayYears(today: LocalDate): List<Int> {
        load()
        return TimetableEngine.missingHolidayYears(holidays, today)
    }

    private companion object {
        const val TAG = "TimetableRepository"
    }

    /** 요일 종류([dayKey] = DayType.key)의 역·방향 출발 시각 (운행일 기준 분, 오름차순). 길찾기용. */
    suspend fun departuresForDay(station: String, direction: Direction, dayKey: String): List<Int> {
        val tf = load()
        val clocks = tf.timetables[station]?.get(dayKey)?.get(direction.name).orEmpty()
        return TimetableEngine.toDepartures(clocks).map { it.minuteOfServiceDay }
    }

    suspend fun dayTypeFor(now: LocalDateTime): DayType {
        load()
        return TimetableEngine.dayType(TimetableEngine.serviceDate(now), holidays)
    }

    /** 지금 시각 기준 운행일의 해당 역·방향 전체 시간표. */
    suspend fun departures(station: String, direction: Direction, now: LocalDateTime): List<Departure> {
        val tf = load()
        val dayType = TimetableEngine.dayType(TimetableEngine.serviceDate(now), holidays)
        val clocks = tf.timetables[station]?.get(dayType.key)?.get(direction.name).orEmpty()
        return TimetableEngine.toDepartures(clocks)
    }
}
