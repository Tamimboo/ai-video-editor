package com.aivideoeditor.app.ui

import android.content.Context
import com.aivideoeditor.agent.ActivitySummary
import com.aivideoeditor.timeline.TimelineEvent
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Step 12: chat messages, AI Activity feed and round history,
 * persisted as JSON files in app storage so they survive reopening
 * the app (events are also mirrored into the Room history table).
 * Snapshots are project JSON (ProjectJson), so a round can be
 * undone/redone or compared even after restarting the app.
 */

data class ChatMessage(val role: String, val text: String, val atEpochMs: Long)

data class ActivityEntry(
    val roundId: String?,
    val summary: String,
    val clipId: String?,
    val status: String,
    val atEpochMs: Long,
)

data class RoundRecord(
    val roundId: String,
    val instruction: String,
    val summary: String,
    val beforeJson: String,
    val afterJson: String,
    val eventCount: Int,
    val atEpochMs: Long,
)

/** Shared in-app state so Timeline/Preview can show AI changes. */
object AiSharedState {
    var lastChangedClipId: String? = null
    var playheadMs: Long = 0L
    /** Project JSON snapshot for before/after compare in Preview. */
    var compareBeforeJson: String? = null
    var compareLabel: String = ""
}

class AiActivityStore(context: Context) {
    private val filesDir: File = context.applicationContext.filesDir

    private fun file(kind: String, projectId: String): File =
        File(filesDir, "ai-$kind-$projectId.json")

    private fun readArray(kind: String, projectId: String): JSONArray = try {
        val f = file(kind, projectId)
        if (f.exists()) JSONArray(f.readText()) else JSONArray()
    } catch (e: Exception) {
        JSONArray()
    }

    private fun writeArray(kind: String, projectId: String, array: JSONArray, cap: Int) {
        try {
            val trimmed = JSONArray()
            val start = maxOf(0, array.length() - cap)
            for (i in start until array.length()) trimmed.put(array.get(i))
            file(kind, projectId).writeText(trimmed.toString())
        } catch (e: Exception) {
            // History is best-effort; editing must never break on it.
        }
    }

    fun loadChat(projectId: String): List<ChatMessage> {
        val array = readArray("chat", projectId)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            ChatMessage(o.optString("role"), o.optString("text"), o.optLong("at"))
        }
    }

    fun saveChat(projectId: String, messages: List<ChatMessage>) {
        val array = JSONArray()
        messages.forEach { m ->
            array.put(JSONObject().put("role", m.role).put("text", m.text).put("at", m.atEpochMs))
        }
        writeArray("chat", projectId, array, 200)
    }

    fun loadActivity(projectId: String): List<ActivityEntry> {
        val array = readArray("activity", projectId)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            ActivityEntry(
                roundId = o.optString("roundId").ifBlank { null },
                summary = o.optString("summary"),
                clipId = o.optString("clipId").ifBlank { null },
                status = o.optString("status"),
                atEpochMs = o.optLong("at"),
            )
        }
    }

    fun saveActivity(projectId: String, entries: List<ActivityEntry>) {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(
                JSONObject()
                    .put("roundId", e.roundId ?: "")
                    .put("summary", e.summary)
                    .put("clipId", e.clipId ?: "")
                    .put("status", e.status)
                    .put("at", e.atEpochMs),
            )
        }
        writeArray("activity", projectId, array, 300)
    }

    fun loadRounds(projectId: String): List<RoundRecord> {
        val array = readArray("rounds", projectId)
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            RoundRecord(
                roundId = o.optString("roundId"),
                instruction = o.optString("instruction"),
                summary = o.optString("summary"),
                beforeJson = o.optString("beforeJson"),
                afterJson = o.optString("afterJson"),
                eventCount = o.optInt("eventCount"),
                atEpochMs = o.optLong("at"),
            )
        }
    }

    fun saveRounds(projectId: String, rounds: List<RoundRecord>) {
        val array = JSONArray()
        rounds.forEach { r ->
            array.put(
                JSONObject()
                    .put("roundId", r.roundId)
                    .put("instruction", r.instruction)
                    .put("summary", r.summary)
                    .put("beforeJson", r.beforeJson)
                    .put("afterJson", r.afterJson)
                    .put("eventCount", r.eventCount)
                    .put("at", r.atEpochMs),
            )
        }
        writeArray("rounds", projectId, array, 50)
    }

    companion object {
        fun entryFor(event: TimelineEvent): ActivityEntry = ActivityEntry(
            roundId = event.roundId,
            summary = ActivitySummary.eventSummary(event),
            clipId = event.clipId,
            status = event.status.name,
            atEpochMs = event.atEpochMs,
        )

        fun eventJson(event: TimelineEvent): String = JSONObject()
            .put("id", event.id)
            .put("type", event.type.name)
            .put("clipId", event.clipId ?: "")
            .put("trackId", event.trackId ?: "")
            .put("actor", event.actor.name)
            .put("reason", event.reason ?: "")
            .put("confidence", event.confidence ?: JSONObject.NULL)
            .put("status", event.status.name)
            .put("roundId", event.roundId ?: "")
            .put("summary", ActivitySummary.eventSummary(event))
            .put("at", event.atEpochMs)
            .toString()
    }
}
