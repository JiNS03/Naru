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
    /** 순서(sortOrder)는 DB 값을 유지한다. 편집 창이 열 때의 옛 순서로 덮어써서 순서가 되돌아가던 문제. */
    suspend fun update(favorite: Favorite) {
        val current = dao.getAll().firstOrNull { it.id == favorite.id }
        dao.update(if (current != null) favorite.copy(sortOrder = current.sortOrder) else favorite)
    }
    suspend fun remove(favorite: Favorite) = dao.delete(favorite)

    /** 이름만 있는 그룹. 예전의 활성 시간대 칸(startMinute/endMinute)은 DB에 남아 있지만 쓰지 않는다. */
    suspend fun addGroup(name: String): Long =
        dao.insertGroup(FavGroup(name = name.trim().take(12), startMinute = 0, endMinute = 0, sortOrder = dao.getGroups().size))

    suspend fun renameGroup(group: FavGroup, name: String) = dao.updateGroup(group.copy(name = name.trim().take(12)))

    /** 즐겨찾기를 다른 그룹으로 옮긴다. null 이면 그룹 없음. */
    suspend fun setGroup(favorite: Favorite, groupId: Long?) = update(favorite.copy(groupId = groupId))

    suspend fun updateGroup(group: FavGroup) = dao.updateGroup(group)

    suspend fun removeGroup(group: FavGroup) {
        dao.clearGroup(group.id)
        dao.deleteGroup(group)
    }

    /**
     * [favorite] 을 [neighbor] 자리로 옮긴다 (둘의 자리를 바꾼다). 그룹·종류로 걸러 본 목록에서도
     * 화면에 보이는 바로 위·아래 즐겨찾기와 바뀌어야 해서 이웃을 직접 받는다.
     */
    suspend fun swap(favorite: Favorite, neighbor: Favorite) {
        val list = dao.getAll().toMutableList()
        val i = list.indexOfFirst { it.id == favorite.id }
        val j = list.indexOfFirst { it.id == neighbor.id }
        if (i < 0 || j < 0 || i == j) return
        val a = list[i]
        list[i] = list[j]
        list[j] = a
        list.forEachIndexed { idx, f -> if (f.sortOrder != idx) dao.update(f.copy(sortOrder = idx)) }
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
