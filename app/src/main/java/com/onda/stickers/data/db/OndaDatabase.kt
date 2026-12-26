package com.onda.stickers.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PackEntity::class, StickerEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class OndaDatabase : RoomDatabase() {
    abstract fun dao(): OndaDao

    companion object {
        fun create(context: Context): OndaDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                OndaDatabase::class.java,
                "onda.db",
            ).build()
    }
}
