package com.daejeontransit.app.data.fav

import kotlinx.coroutines.flow.Flow

class FavoriteRepository(private val dao: FavoriteDao) {
    val favorites: Flow<List<Favorite>> = dao.observeAll()
    val groups: Flow<List<FavGroup>> = dao.observeGroups()

    suspend fun all() = dao.getAll()
    suspend fun allGroups() = dao.getGroups()

    suspend fun findSubway(station: String, direction: String) = dao.find(FavoriteType.SUBWAY, station, direction)
    suspend fun findBusStop(stopId: String) = dao.find(FavoriteType.BUS_STOP, stopId, null)

    /** 지하철은 역·방향이 같으면 하나만 둔다 (두 번 눌러 두 개가 생기던 문제). */
    suspend fun add(favorite: Favorite): Long {
        if (favorite.type == FavoriteType.SUBWAY) dao.find(FavoriteType.SUBWAY, favorite.placeKey, favorite.direction)?.let { return it.id }
        return dao.insert(favorite.copy(sortOrder = dao.nextSortOrder()))
    }

    /** 이미 생긴 지하철 중복 즐겨찾기를 정리한다. 앞의 것(알림·그룹 설정이 있으면 그것)을 남긴다. */
    suspend fun removeDuplicateSubway() {
        dao.getAll().filter { it.type == FavoriteType.SUBWAY }
            .groupBy { it.placeKey to it.direction }
            .values.filter { it.size > 1 }
            .forEach { same ->
                val keep = same.firstOrNull { it.lastTrainAlert || it.groupId != null } ?: same.first()
                same.filter { it.id != keep.id }.forEach { dao.delete(it) }
            }
    }
    suspend fun update(favorite: Favorite) = dao.update(favorite)
    suspend fun remove(favorite: Favorite) = dao.delete(favorite)

    /** 이름만 있는 그룹. 예전의 활성 시간대 칸(startMinute/endMinute)은 DB에 남아 있지만 쓰지 않는다. */
    suspend fun addGroup(name: String): Long =
        dao.insertGroup(FavGroup(name = name.trim().take(12), startMinute = 0, endMinute = 0, sortOrder = dao.getGroups().size))

    suspend fun renameGroup(group: FavGroup, name: String) = dao.updateGroup(group.copy(name = name.trim().take(12)))

    /** 즐겨찾기를 다른 그룹으로 옮긴다. null 이면 그룹 없음. */
    suspend fun setGroup(favorite: Favorite, groupId: Long?) = dao.update(favorite.copy(groupId = groupId))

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

}
