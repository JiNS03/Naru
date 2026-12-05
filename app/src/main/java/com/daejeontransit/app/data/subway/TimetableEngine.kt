package com.daejeontransit.app.data.subway

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * 시간표 계산만 담당하는 순수 로직. 안드로이드에 의존하지 않아 단위 테스트가 쉽다.
 *
 * 운행일 규칙: 새벽 3시 전은 전날 운행으로 본다. 그래서 00:04 막차는 전날 시간표의 끝에 온다.
 */
object TimetableEngine {
    const val SERVICE_DAY_START_MIN = 3 * 60
    private const val DAY_MIN = 24 * 60

    /** 지금 시각이 속한 운행일. */
    fun serviceDate(now: LocalDateTime): LocalDate =
        if (now.hour * 60 + now.minute < SERVICE_DAY_START_MIN) now.toLocalDate().minusDays(1)
        else now.toLocalDate()

    /** 운행일 기준 지금이 몇 분째인지. 새벽 1시는 25*60 이 된다. */
    fun minuteOfServiceDay(now: LocalDateTime): Int {
        val m = now.hour * 60 + now.minute
        return if (m < SERVICE_DAY_START_MIN) m + DAY_MIN else m
    }

    fun dayType(date: LocalDate, holidays: Set<LocalDate>): DayType = when {
        date in holidays || date.dayOfWeek == DayOfWeek.SUNDAY -> DayType.HOLIDAY
        date.dayOfWeek == DayOfWeek.SATURDAY -> DayType.SATURDAY
        else -> DayType.WEEKDAY
    }

    /** 공휴일 목록에 날짜가 하나도 없는 해(올해, 내년 중). 비어 있지 않으면 holidays.json 갱신이 필요하다. */
    fun missingHolidayYears(holidays: Set<LocalDate>, today: LocalDate): List<Int> {
        val years = holidays.mapTo(HashSet()) { it.year }
        return listOf(today.year, today.year + 1).filter { it !in years }
    }

    fun parseClock(clock: String): Int {
        val (h, m) = clock.split(":").map { it.toInt() }
        val minutes = h * 60 + m
        return if (minutes < SERVICE_DAY_START_MIN) minutes + DAY_MIN else minutes
    }

    fun toDepartures(clocks: List<String>): List<Departure> =
        clocks.map { Departure(it, parseClock(it)) }.sortedBy { it.minuteOfServiceDay }

    /**
     * 지금 이후 출발하는 열차들. 같은 분에 출발하는 열차는 아직 안 떠난 것으로 본다
     * (시간표가 분 단위라서 초 단위 오차가 있다).
     */
    fun upcoming(departures: List<Departure>, now: LocalDateTime, limit: Int = Int.MAX_VALUE): List<Departure> {
        val nowMin = minuteOfServiceDay(now)
        return departures.filter { it.minuteOfServiceDay >= nowMin }.take(limit)
    }

    fun minutesUntil(departure: Departure, now: LocalDateTime): Int =
        departure.minuteOfServiceDay - minuteOfServiceDay(now)

    /**
     * 도보 시간을 반영해 "몇 분 뒤에 나가야 하는지". 음수면 이미 늦었다는 뜻.
     */
    fun minutesUntilLeave(departure: Departure, now: LocalDateTime, walkMinutes: Int): Int =
        minutesUntil(departure, now) - walkMinutes

    /** 도보 시간을 감안해 아직 탈 수 있는 첫 열차. */
    fun firstCatchable(departures: List<Departure>, now: LocalDateTime, walkMinutes: Int): Departure? =
        upcoming(departures, now).firstOrNull { minutesUntilLeave(it, now, walkMinutes) >= 0 }

    fun lastTrain(departures: List<Departure>): Departure? = departures.maxByOrNull { it.minuteOfServiceDay }

    /** "HH:MM" 표기를 운행일 분에서 다시 만든다. */
    fun formatMinute(minuteOfServiceDay: Int): String {
        val m = ((minuteOfServiceDay % DAY_MIN) + DAY_MIN) % DAY_MIN
        return "%02d:%02d".format(m / 60, m % 60)
    }

    /** 운행일 분 → 실제 날짜·시각. */
    fun toDateTime(serviceDate: LocalDate, minuteOfServiceDay: Int): LocalDateTime =
        serviceDate.atStartOfDay().plusMinutes(minuteOfServiceDay.toLong())
}
