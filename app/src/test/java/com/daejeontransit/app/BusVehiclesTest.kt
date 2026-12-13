package com.daejeontransit.app

import com.daejeontransit.app.data.bus.BusVehicleFile
import com.daejeontransit.app.data.bus.BusVehicleIndex
import kotlinx.serialization.json.Json
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BusVehiclesTest {
    @Test fun `저상으로 등록된 차량만 저상, 모르는 차량은 표시하지 않음`() {
        val idx = BusVehicleIndex(listOf("대전75자9816"))
        assertTrue(idx.isLowFloor("대전75자9816"))
        assertTrue(idx.isLowFloor(" 대전75자 9816 ")) // 공백이 섞여 와도
        assertFalse(idx.isLowFloor("대전75자0000"))
        assertFalse(idx.isLowFloor(null))
    }

    @Test fun `내장 파일 - 대전 차량 대부분이 들어 있고 저상 목록이 있다`() {
        val f = File("src/main/assets/bus_vehicles.json")
        val data = Json { ignoreUnknownKeys = true }.decodeFromString<BusVehicleFile>(f.readText(Charsets.UTF_8))
        assertTrue("차량 수가 너무 적음: ${data.total}", data.total > 1000)
        assertTrue(data.lowFloor.size in 100 until data.total)
        // 실제 도착정보 샘플(proxy/test/fixtures)의 차량번호 형식과 같다: 대전75자1234
        assertTrue(data.lowFloor.all { Regex("""^[가-힣]{2}\d{2}[가-힣]\d{4}$|^[가-힣]\d{4}$""").matches(it) })
    }
}
