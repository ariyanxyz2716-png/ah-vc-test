package com.ah.vcam.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "media")
data class MediaEntity(
    @PrimaryKey val uri: String,
    val name: String,
    val type: String,
    val size: Long = -1,
    val durationMs: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val addedAt: Long = 0,
    val lastOpenedAt: Long = 0,
    val favorite: Boolean = false,
    val positionMs: Long = 0,
)

@Entity(tableName = "playlists")
data class PlaylistEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "uri"],
    foreignKeys = [
        ForeignKey(PlaylistEntity::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(MediaEntity::class, ["uri"], ["uri"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("uri")],
)
data class PlaylistItemEntity(val playlistId: Long, val uri: String, val addedAt: Long)

@Entity(tableName = "streams")
data class StreamEntity(
    @PrimaryKey val url: String,
    val favorite: Boolean = false,
    val lastUsedAt: Long = 0,
)

@Entity(tableName = "profiles")
data class ProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val videoUri: String = "",
    val imageUri: String = "",
    val streamUrl: String = "",
    val mediaType: String = "VIDEO",
    val speed: Float = 1f,
    val loop: Boolean = false,
    val volume: Float = 1f,
    val aspect: String = "FIT",
    val rotation: Int = 0,
    val zoomMode: String = "FIT",
    val active: Boolean = false,
    val createdAt: Long = 0,
    val lastUsedAt: Long = 0,
)

@Entity(tableName = "activity")
data class ActivityEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val text: String, val at: Long)

@Dao
interface MediaDao {
    @Query("SELECT * FROM media ORDER BY addedAt DESC") fun all(): Flow<List<MediaEntity>>
    @Query("SELECT * FROM media WHERE uri = :uri") suspend fun get(uri: String): MediaEntity?
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(item: MediaEntity): Long
    @Update suspend fun update(item: MediaEntity)
    @Query("UPDATE media SET favorite = NOT favorite WHERE uri = :uri") suspend fun toggleFavorite(uri: String)
    @Query("UPDATE media SET lastOpenedAt = :at WHERE uri = :uri") suspend fun opened(uri: String, at: Long)
    @Query("UPDATE media SET positionMs = :positionMs WHERE uri = :uri") suspend fun savePosition(uri: String, positionMs: Long)
    @Query("UPDATE media SET name = :name WHERE uri = :uri") suspend fun rename(uri: String, name: String)
    @Query("UPDATE media SET lastOpenedAt = 0, positionMs = 0") suspend fun clearRecent()
    @Query("DELETE FROM media WHERE uri = :uri") suspend fun delete(uri: String)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY name") fun all(): Flow<List<PlaylistEntity>>
    @Query("SELECT * FROM playlist_items ORDER BY addedAt") fun items(): Flow<List<PlaylistItemEntity>>
    @Insert suspend fun insert(playlist: PlaylistEntity): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun add(item: PlaylistItemEntity)
    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId AND uri = :uri") suspend fun remove(playlistId: Long, uri: String)
    @Query("DELETE FROM playlists WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface StreamDao {
    @Query("SELECT * FROM streams ORDER BY favorite DESC, lastUsedAt DESC") fun all(): Flow<List<StreamEntity>>
    @Query("SELECT * FROM streams WHERE url = :url") suspend fun get(url: String): StreamEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(stream: StreamEntity)
    @Query("UPDATE streams SET favorite = NOT favorite WHERE url = :url") suspend fun toggleFavorite(url: String)
    @Query("DELETE FROM streams WHERE url = :url") suspend fun delete(url: String)
    @Query("DELETE FROM streams WHERE favorite = 0") suspend fun clearHistory()
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY active DESC, lastUsedAt DESC, createdAt DESC") fun all(): Flow<List<ProfileEntity>>
    @Query("SELECT * FROM profiles WHERE id = :id") suspend fun get(id: Long): ProfileEntity?
    @Insert suspend fun insert(profile: ProfileEntity): Long
    @Update suspend fun update(profile: ProfileEntity)
    @Query("DELETE FROM profiles WHERE id = :id") suspend fun delete(id: Long)
    @Query("UPDATE profiles SET active = 0") suspend fun deactivateAll()
    @Query("UPDATE profiles SET active = 1, lastUsedAt = :at WHERE id = :id") suspend fun setActive(id: Long, at: Long)
    @Transaction suspend fun activate(id: Long, at: Long) { deactivateAll(); setActive(id, at) }
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity ORDER BY at DESC, id DESC LIMIT 20") fun recent(): Flow<List<ActivityEntity>>
    @Insert suspend fun insert(entry: ActivityEntity)
    @Query("DELETE FROM activity") suspend fun clear()
}

/**
 * Schema version 1 is the first database. When the schema changes, raise the
 * version and add a Migration; never enable destructive fallback.
 */
@Database(
    entities = [MediaEntity::class, PlaylistEntity::class, PlaylistItemEntity::class,
        StreamEntity::class, ProfileEntity::class, ActivityEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun media(): MediaDao
    abstract fun playlists(): PlaylistDao
    abstract fun streams(): StreamDao
    abstract fun profiles(): ProfileDao
    abstract fun activity(): ActivityDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "ahvcam.db")
                .build().also { instance = it }
        }
    }
}
