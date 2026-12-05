package com.daejeontransit.app

import com.daejeontransit.app.data.subway.TimetableEngine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 실제 앱에 들어가는 subway_line1.json 을 읽어 공식 시간표(data/timetable.csv)와 맞는지 본다. */
class SubwayTimetableAssetTest {
    private val root: JsonObject by lazy {
        val file = listOf("src/main/assets/subway_line1.json", "app/src/main/assets/subway_line1.json")
            .map(::File).first { it.exists() }
        Json.parseToJsonElement(file.readText()).jsonObject
    }
    private val tables get() = root.getValue("timetables").jsonObject
    private val stations get() = root.getValue("stations").jsonArray.map { it.jsonPrimitive.content }

    private fun times(station: String, day: String, dir: String): List<String> =
        tables[station]?.jsonObject?.get(day)?.jsonObject?.get(dir)?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()

    @Test fun `예시 시간표가 아니다`() {
        assertFalse(root.getValue("isSample").jsonPrimitive.boolean)
    }

    @Test fun `시청역 평일 반석 방향 첫차 05시38분 막차 23시59분`() {
        val deps = TimetableEngine.toDepartures(times("시청", "weekday", "BANSEOK"))
        assertEquals("05:38", deps.first().clock)
        assertEquals("23:59", TimetableEngine.lastTrain(deps)?.clock)
    }

    @Test fun `중앙로역 평일 판암 방향 첫차 05시44분 막차는 자정 넘은 00시04분`() {
        val deps = TimetableEngine.toDepartures(times("중앙로", "weekday", "PANAM"))
        assertEquals("05:44", deps.first().clock)
        assertEquals("00:04", TimetableEngine.lastTrain(deps)?.clock)
    }

    @Test fun `종착역에서는 그 방향 출발이 없다`() {
        assertEquals("반석", stations.first())
        assertEquals("판암", stations.last())
        for (day in listOf("weekday", "saturday", "holiday")) {
            assertTrue("반석 $day BANSEOK", times("반석", day, "BANSEOK").isEmpty())
            assertTrue("판암 $day PANAM", times("판암", day, "PANAM").isEmpty())
            // 반대 방향은 출발이 있어야 한다
            assertTrue("반석 $day PANAM", times("반석", day, "PANAM").isNotEmpty())
            assertTrue("판암 $day BANSEOK", times("판암", day, "BANSEOK").isNotEmpty())
        }
    }

    @Test fun `토요일은 휴일 시간표와 같다`() {
        assertEquals(22, stations.size)
        for (s in stations) for (d in listOf("BANSEOK", "PANAM")) {
            assertEquals("$s $d", times(s, "holiday", d), times(s, "saturday", d))
        }
    }
}
