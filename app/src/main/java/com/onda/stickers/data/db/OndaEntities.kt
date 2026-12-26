package com.onda.stickers.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "packs")
data class PackEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kind: String,
    val inWhatsApp: Boolean,
    val imageDataVersion: Long,
    val trayIconPath: String?,
    val createdAt: Long,
)

@Entity(
    tableName = "stickers",
    foreignKeys = [
        ForeignKey(
            entity = PackEntity::class,
            parentColumns = ["id"],
            childColumns = ["packId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("packId")],
)
data class StickerEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val position: Int,
    val hasSound: Boolean,
    val soundSeconds: Float?,
    val textOverlay: String?,
    val doodle: Boolean,
    val frameMode: String,
    val artPath: String?,
    val soundPath: String?,
    val emojis: String,
    val accessibilityText: String?,
)
