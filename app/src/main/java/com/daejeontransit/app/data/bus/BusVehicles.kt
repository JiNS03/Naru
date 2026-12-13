package com.daejeontransit.app.data.bus

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** assets/bus_vehicles.json (tools/bus_vehicles_to_json.py). 저상·캐릭터 버스의 차량번호만 담는다. */
@Serializable
data class BusVehicleFile(
    val version: String,
    val source: String = "",
    val total: Int = 0,
    val lowFloor: List<String> = emptyList(),
    val character: List<String> = emptyList(),
)

/** 순수 조회 (단위 테스트용). 차량번호는 앞뒤 공백과 가운데 공백을 무시하고 비교한다. */
class BusVehicleIndex(lowFloor: Collection<String>, character: Collection<String> = emptyList()) {
    private val low = lowFloor.map(::normalize).toHashSet()
    private val chars = character.map(::normalize).toHashSet()

    /** 대전시 차량등록정보에서 저상버스로 등록된 차량인지. 모르면 false (표시하지 않음). */
    fun isLowFloor(plate: String?): Boolean = plate != null && normalize(plate) in low

    fun isCharacter(plate: String?): Boolean = plate != null && normalize(plate) in chars

    companion object {
        fun normalize(plate: String) = plate.replace(" ", "").trim()
    }
}

/** 앱 내장 차량 정보. 처음 쓸 때 한 번 읽는다 (9KB 정도). 파일이 없거나 깨지면 아무것도 표시하지 않는다. */
class BusVehicles(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    val index: BusVehicleIndex by lazy {
        runCatching {
            val text = context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val f = json.decodeFromString<BusVehicleFile>(text)
            BusVehicleIndex(f.lowFloor, f.character)
        }.getOrDefault(BusVehicleIndex(emptyList()))
    }

    fun isLowFloor(plate: String?): Boolean = index.isLowFloor(plate)

    companion object {
        const val ASSET = "bus_vehicles.json"
    }
}
