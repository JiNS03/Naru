package com.daejeontransit.app.data.fav

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter fun fromType(t: FavoriteType): String = t.name
    @TypeConverter fun toType(s: String): FavoriteType = FavoriteType.valueOf(s)
}

/** 2판: favorites.note 추가 (자동 이전, 기존 즐겨찾기는 그대로 남는다) */
@Database(
    entities = [Favorite::class, FavGroup::class],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "transit.db")
                .build().also { instance = it }
        }
    }
}
