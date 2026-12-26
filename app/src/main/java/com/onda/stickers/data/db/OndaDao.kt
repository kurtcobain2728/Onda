package com.onda.stickers.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface OndaDao {
    @Query("SELECT * FROM packs ORDER BY createdAt ASC")
    fun getPacksBlocking(): List<PackEntity>

    @Query("SELECT * FROM stickers ORDER BY packId ASC, position ASC")
    fun getStickersBlocking(): List<StickerEntity>

    @Query("SELECT * FROM stickers WHERE packId = :packId ORDER BY position ASC")
    fun getStickersForBlocking(packId: String): List<StickerEntity>

    @Query("SELECT createdAt FROM packs WHERE id = :packId LIMIT 1")
    suspend fun createdAt(packId: String): Long?

    @Upsert
    suspend fun upsertPack(pack: PackEntity)

    @Upsert
    suspend fun upsertStickers(stickers: List<StickerEntity>)

    @Query("DELETE FROM stickers WHERE packId = :packId")
    suspend fun deleteStickersFor(packId: String)

    @Query("DELETE FROM packs WHERE id = :packId")
    suspend fun deletePack(packId: String)
}
