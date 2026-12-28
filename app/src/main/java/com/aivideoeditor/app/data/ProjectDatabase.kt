package com.aivideoeditor.app.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val version: Int,
    val widthPx: Int,
    val heightPx: Int,
    val frameRate: Double,
    val timelineJson: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Entity(tableName = "media")
data class MediaEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val uriString: String,
    val displayName: String,
    val mimeType: String?,
    val durationMs: Long,
    val widthPx: Int,
    val heightPx: Int,
    val rotationDegrees: Int,
    val bitrateBps: Long,
    val thumbnailPath: String?,
    val createdAtEpochMs: Long,
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val roundId: String?,
    val eventJson: String,
    val createdAtEpochMs: Long,
)

@Dao
interface ProjectDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertProject(project: ProjectEntity)

    @Query("SELECT * FROM projects ORDER BY updatedAtEpochMs DESC LIMIT 1")
    fun latestProject(): ProjectEntity?

    @Query("SELECT * FROM projects ORDER BY updatedAtEpochMs DESC")
    fun allProjects(): List<ProjectEntity>

    @Query("DELETE FROM projects WHERE id = :projectId")
    fun deleteProject(projectId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsertMedia(media: MediaEntity)

    @Query("SELECT * FROM media WHERE projectId = :projectId ORDER BY createdAtEpochMs ASC")
    fun mediaForProject(projectId: String): List<MediaEntity>

    @Query("DELETE FROM media WHERE projectId = :projectId")
    fun deleteMediaForProject(projectId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertHistory(history: HistoryEntity)

    @Query("SELECT * FROM history WHERE projectId = :projectId ORDER BY createdAtEpochMs ASC")
    fun historyForProject(projectId: String): List<HistoryEntity>
}

@Database(
    entities = [ProjectEntity::class, MediaEntity::class, HistoryEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ProjectDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
}
