package com.daejeontransit.app.data.fav

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteDao {
    @Query("SELECT * FROM favorites ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<Favorite>>

    @Query("SELECT * FROM favorites ORDER BY sortOrder, id")
    suspend fun getAll(): List<Favorite>

    @Query("SELECT * FROM favorites WHERE type = :type AND placeKey = :placeKey AND (direction IS :direction)")
    suspend fun find(type: FavoriteType, placeKey: String, direction: String?): Favorite?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM favorites")
    suspend fun nextSortOrder(): Int

    @Insert
    suspend fun insert(favorite: Favorite): Long

    @Update
    suspend fun update(favorite: Favorite)

    @Delete
    suspend fun delete(favorite: Favorite)

    @Query("SELECT * FROM fav_groups ORDER BY sortOrder, id")
    fun observeGroups(): Flow<List<FavGroup>>

    @Query("SELECT * FROM fav_groups ORDER BY sortOrder, id")
    suspend fun getGroups(): List<FavGroup>

    @Insert
    suspend fun insertGroup(group: FavGroup): Long

    @Update
    suspend fun updateGroup(group: FavGroup)

    @Delete
    suspend fun deleteGroup(group: FavGroup)

    @Query("UPDATE favorites SET groupId = NULL WHERE groupId = :groupId")
    suspend fun clearGroup(groupId: Long)
}
