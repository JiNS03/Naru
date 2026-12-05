package com.daejeontransit.app.data.fav

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class FavoriteType { SUBWAY, BUS_STOP }

/**
 * 즐겨찾기 하나. 지하철은 역+방향, 버스는 정류장 단위.
 * [routeFilter]가 비어 있으면 그 정류장의 모든 노선을 보여 준다.
 */
@Entity(tableName = "favorites")
data class Favorite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: FavoriteType,
    /** 지하철: 역 이름 / 버스: 정류장 번호(표지판 5자리, 예전 항목은 정류소ID 7자리) */
    val placeKey: String,
    /** 지하철: Direction.name / 버스: null */
    val direction: String? = null,
    val title: String,
    val walkMinutes: Int = 0,
    val groupId: Long? = null,
    val sortOrder: Int = 0,
    val lastTrainAlert: Boolean = false,
    val routeFilter: String = "",
)

/** 즐겨찾기 묶음. 활성 시간대([startMinute]~[endMinute], 하루 분)에 홈과 위젯에 먼저 뜬다. */
@Entity(tableName = "fav_groups")
data class FavGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    val sortOrder: Int = 0,
) {
    /** 자정을 넘는 시간대(22:00~01:00)도 처리한다. */
    fun isActiveAt(minuteOfDay: Int): Boolean =
        if (startMinute <= endMinute) minuteOfDay in startMinute until endMinute
        else minuteOfDay >= startMinute || minuteOfDay < endMinute
}
