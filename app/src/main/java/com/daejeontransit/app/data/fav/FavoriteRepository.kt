package com.daejeontransit.app.data.fav

import kotlinx.coroutines.flow.Flow
import java.time.LocalTime

class FavoriteRepository(private val dao: FavoriteDao) {
    val favorites: Flow<List<Favorite>> = dao.observeAll()
    val groups: Flow<List<FavGroup>> = dao.observeGroups()

    suspend fun all() = dao.getAll()
    suspend fun allGroups() = dao.getGroups()

    suspend fun findSubway(station: String, direction: String) = dao.find(FavoriteType.SUBWAY, station, direction)
    suspend fun findBusStop(stopId: String) = dao.find(FavoriteType.BUS_STOP, stopId, null)

    suspend fun add(favorite: Favorite): Long = dao.insert(favorite.copy(sortOrder = dao.nextSortOrder()))
    suspend fun update(favorite: Favorite) = dao.update(favorite)
    suspend fun remove(favorite: Favorite) = dao.delete(favorite)

    suspend fun addGroup(name: String, start: LocalTime, end: LocalTime) =
        dao.insertGroup(FavGroup(name = name, startMinute = start.toSecondOfDay() / 60, endMinute = end.toSecondOfDay() / 60))

    suspend fun updateGroup(group: FavGroup) = dao.updateGroup(group)

    suspend fun removeGroup(group: FavGroup) {
        dao.clearGroup(group.id)
        dao.deleteGroup(group)
    }

    /** 순서 바꾸기: 위로/아래로 한 칸. */
    suspend fun move(favorite: Favorite, delta: Int) {
        val list = dao.getAll().toMutableList()
        val i = list.indexOfFirst { it.id == favorite.id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return
        list.add(j, list.removeAt(i))
        list.forEachIndexed { idx, f -> if (f.sortOrder != idx) dao.update(f.copy(sortOrder = idx)) }
    }

    companion object {
        /** 지금 시각에 활성인 그룹. 겹치면 정렬 순서가 앞선 그룹. */
        fun activeGroup(groups: List<FavGroup>, minuteOfDay: Int): FavGroup? =
            groups.firstOrNull { it.isActiveAt(minuteOfDay) }
    }
}
