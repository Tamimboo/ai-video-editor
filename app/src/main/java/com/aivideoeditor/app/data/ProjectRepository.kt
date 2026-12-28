package com.aivideoeditor.app.data

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.room.Room
import com.aivideoeditor.timeline.AddClip
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.CommandResult
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.DefaultTimelineEngine
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.Track
import com.aivideoeditor.timeline.TrackType
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Step 5: import, metadata, thumbnail, Room storage and autosave.
 * Every change is written to Room immediately, so the project
 * survives closing the app. Media files themselves are never
 * copied or modified; only the content Uri is stored, with
 * persistable read permission taken at import time.
 */
class ProjectRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db: ProjectDatabase = Room.databaseBuilder(
        appContext,
        ProjectDatabase::class.java,
        "projects.db",
    ).build()
    private val dao = db.projectDao()
    private val engine = DefaultTimelineEngine()
    private val io = Executors.newSingleThreadExecutor()

    fun loadLatest(onResult: (Project?, List<MediaEntity>) -> Unit) {
        io.execute {
            val entity = dao.latestProject()
            val project = entity?.let { runCatching { ProjectJson.decode(it.timelineJson) }.getOrNull() }
            val media = if (project != null) dao.mediaForProject(project.id) else emptyList()
            onResult(project, media)
        }
    }

    fun createProject(name: String, onResult: (Project) -> Unit) {
        io.execute {
            val now = System.currentTimeMillis()
            val project = Project(
                id = UUID.randomUUID().toString(),
                name = name,
                tracks = listOf(
                    Track(id = "track-video", type = TrackType.VIDEO, name = "Video"),
                    Track(id = "track-overlay", type = TrackType.OVERLAY, name = "Overlay"),
                    Track(id = "track-voice", type = TrackType.VOICE, name = "Voice"),
                    Track(id = "track-music", type = TrackType.MUSIC, name = "Music"),
                    Track(id = "track-subtitle", type = TrackType.SUBTITLE, name = "Subtitle"),
                    Track(id = "track-effect", type = TrackType.EFFECT, name = "Effect"),
                ),
                createdAtEpochMs = now,
                updatedAtEpochMs = now,
            )
            saveProject(project)
            onResult(project)
        }
    }

    /** Autosave: call after every timeline change. */
    fun save(project: Project, onDone: () -> Unit = {}) {
        io.execute {
            saveProject(project.copy(updatedAtEpochMs = System.currentTimeMillis()))
            onDone()
        }
    }

    fun deleteProject(projectId: String, onDone: () -> Unit) {
        io.execute {
            dao.deleteMediaForProject(projectId)
            dao.deleteProject(projectId)
            onDone()
        }
    }

    /**
     * Import one video: read metadata, save a thumbnail, add a clip
     * at the end of the video track, autosave. Returns the updated
     * project and media row, or an error message.
     */
    fun importVideo(
        project: Project,
        uri: Uri,
        onResult: (Project?, MediaEntity?, String?) -> Unit,
    ) {
        io.execute {
            try {
                runCatching {
                    appContext.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                val mediaId = UUID.randomUUID().toString()
                val metadata = readMetadata(uri)
                val thumbnailPath = saveThumbnail(uri, mediaId)
                val media = MediaEntity(
                    id = mediaId,
                    projectId = project.id,
                    uriString = uri.toString(),
                    displayName = metadata.displayName,
                    mimeType = metadata.mimeType,
                    durationMs = metadata.durationMs,
                    widthPx = metadata.widthPx,
                    heightPx = metadata.heightPx,
                    rotationDegrees = metadata.rotationDegrees,
                    bitrateBps = metadata.bitrateBps,
                    thumbnailPath = thumbnailPath,
                    createdAtEpochMs = System.currentTimeMillis(),
                )
                dao.upsertMedia(media)

                val videoTrack = project.tracks.firstOrNull { it.type == TrackType.VIDEO }
                    ?: run {
                        onResult(null, null, "Video track পাওয়া যায়নি")
                        return@execute
                    }
                val startMs = videoTrack.clips.maxOfOrNull { it.endMs } ?: 0L
                val clip = Clip(
                    id = UUID.randomUUID().toString(),
                    sourceId = mediaId,
                    sourceInMs = 0L,
                    sourceOutMs = metadata.durationMs.coerceAtLeast(1L),
                    startMs = startMs,
                    createdBy = CreatedBy.IMPORT,
                )
                when (val result = engine.apply(project, AddClip(videoTrack.id, clip, CreatedBy.IMPORT), null)) {
                    is CommandResult.Applied -> {
                        val updated = result.project.copy(updatedAtEpochMs = System.currentTimeMillis())
                        saveProject(updated)
                        onResult(updated, media, null)
                    }

                    is CommandResult.Rejected -> {
                        onResult(null, null, result.errors.joinToString { it.message })
                    }
                }
            } catch (e: Exception) {
                onResult(null, null, e.message ?: "Import ব্যর্থ হয়েছে")
            }
        }
    }

    private fun saveProject(project: Project) {
        dao.upsertProject(
            ProjectEntity(
                id = project.id,
                name = project.name,
                version = project.version,
                widthPx = project.widthPx,
                heightPx = project.heightPx,
                frameRate = project.frameRate,
                timelineJson = ProjectJson.encode(project),
                createdAtEpochMs = project.createdAtEpochMs,
                updatedAtEpochMs = project.updatedAtEpochMs,
            ),
        )
    }

    private data class Metadata(
        val displayName: String,
        val mimeType: String?,
        val durationMs: Long,
        val widthPx: Int,
        val heightPx: Int,
        val rotationDegrees: Int,
        val bitrateBps: Long,
    )

    private fun readMetadata(uri: Uri): Metadata {
        var displayName = "video"
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) {
                displayName = cursor.getString(index) ?: displayName
            }
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(appContext, uri)
            fun meta(key: Int): Long =
                retriever.extractMetadata(key)?.toLongOrNull() ?: 0L
            return Metadata(
                displayName = displayName,
                mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                durationMs = meta(MediaMetadataRetriever.METADATA_KEY_DURATION),
                widthPx = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt(),
                heightPx = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt(),
                rotationDegrees = meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION).toInt(),
                bitrateBps = meta(MediaMetadataRetriever.METADATA_KEY_BITRATE),
            )
        } finally {
            retriever.release()
        }
    }

    private fun saveThumbnail(uri: Uri, mediaId: String): String? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            val bitmap: Bitmap = retriever.getFrameAtTime(
                1_000_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
            ) ?: retriever.frameAtTime ?: return null
            val dir = File(appContext.filesDir, "thumbnails").apply { mkdirs() }
            val file = File(dir, "$mediaId.jpg")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
            }
            file.absolutePath
        } catch (e: Exception) {
            null
        } finally {
            retriever.release()
        }
    }
}
