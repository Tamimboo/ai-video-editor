package com.aivideoeditor.app.data

import com.aivideoeditor.timeline.AudioSettings
import com.aivideoeditor.timeline.CaptionWord
import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.ColorSettings
import com.aivideoeditor.timeline.CreatedBy
import com.aivideoeditor.timeline.Effect
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.Track
import com.aivideoeditor.timeline.TrackType
import com.aivideoeditor.timeline.Transform
import com.aivideoeditor.timeline.Transition
import org.json.JSONArray
import org.json.JSONObject

/**
 * Project timeline JSON (format version 1, docs/CONTRACTS.md).
 * Unknown fields are ignored on read so newer files do not break
 * older app versions.
 */
object ProjectJson {

    fun encode(project: Project): String {
        val root = JSONObject()
        root.put("id", project.id)
        root.put("name", project.name)
        root.put("version", project.version)
        root.put("widthPx", project.widthPx)
        root.put("heightPx", project.heightPx)
        root.put("frameRate", project.frameRate)
        project.stylePackId?.let { root.put("stylePackId", it) }
        root.put("createdAtEpochMs", project.createdAtEpochMs)
        root.put("updatedAtEpochMs", project.updatedAtEpochMs)
        val tracks = JSONArray()
        for (track in project.tracks) {
            val t = JSONObject()
            t.put("id", track.id)
            t.put("type", track.type.name)
            t.put("name", track.name)
            t.put("muted", track.muted)
            t.put("hidden", track.hidden)
            t.put("locked", track.locked)
            val clips = JSONArray()
            for (clip in track.clips) clips.put(encodeClip(clip))
            t.put("clips", clips)
            tracks.put(t)
        }
        root.put("tracks", tracks)
        return root.toString()
    }

    private fun encodeClip(clip: Clip): JSONObject {
        val c = JSONObject()
        c.put("id", clip.id)
        c.put("sourceId", clip.sourceId)
        c.put("sourceInMs", clip.sourceInMs)
        c.put("sourceOutMs", clip.sourceOutMs)
        c.put("startMs", clip.startMs)
        c.put("speed", clip.speed)
        c.put("createdBy", clip.createdBy.name)
        c.put("locked", clip.locked)
        clip.text?.let { c.put("text", it) }
        clip.motionGraphicsSceneId?.let { c.put("motionGraphicsSceneId", it) }
        clip.mgSceneJson?.let { c.put("mgSceneJson", it) }
        clip.transitionIn?.let { tr ->
            c.put(
                "transitionIn",
                JSONObject().put("type", tr.type).put("durationMs", tr.durationMs),
            )
        }
        c.put(
            "transform",
            JSONObject()
                .put("scale", clip.transform.scale)
                .put("offsetXFraction", clip.transform.offsetXFraction)
                .put("offsetYFraction", clip.transform.offsetYFraction)
                .put("rotationDegrees", clip.transform.rotationDegrees)
                .put("opacity", clip.transform.opacity)
                .put("cropLeftFraction", clip.transform.cropLeftFraction)
                .put("cropTopFraction", clip.transform.cropTopFraction)
                .put("cropRightFraction", clip.transform.cropRightFraction)
                .put("cropBottomFraction", clip.transform.cropBottomFraction),
        )
        c.put(
            "audio",
            JSONObject()
                .put("volume", clip.audio.volume)
                .put("fadeInMs", clip.audio.fadeInMs)
                .put("fadeOutMs", clip.audio.fadeOutMs)
                .put("duckUnderVoice", clip.audio.duckUnderVoice),
        )
        c.put(
            "color",
            JSONObject()
                .put("lookId", clip.color.lookId ?: JSONObject.NULL)
                .put("exposure", clip.color.exposure)
                .put("contrast", clip.color.contrast)
                .put("saturation", clip.color.saturation)
                .put("temperature", clip.color.temperature),
        )
        val effects = JSONArray()
        for (effect in clip.effects) {
            // Step 14: effect params must survive autosave too.
            val params = JSONObject()
            for ((key, value) in effect.params) params.put(key, value)
            effects.put(
                JSONObject().put("id", effect.id).put("type", effect.type)
                    .put("params", params),
            )
        }
        c.put("effects", effects)
        val words = JSONArray()
        for (word in clip.captionWords) {
            words.put(
                JSONObject()
                    .put("text", word.text)
                    .put("startMs", word.startMs)
                    .put("endMs", word.endMs),
            )
        }
        c.put("captionWords", words)
        return c
    }

    fun decode(json: String): Project {
        val root = JSONObject(json)
        val tracks = mutableListOf<Track>()
        val trackArray = root.optJSONArray("tracks") ?: JSONArray()
        for (i in 0 until trackArray.length()) {
            val t = trackArray.getJSONObject(i)
            val clips = mutableListOf<Clip>()
            val clipArray = t.optJSONArray("clips") ?: JSONArray()
            for (j in 0 until clipArray.length()) {
                clips += decodeClip(clipArray.getJSONObject(j))
            }
            tracks += Track(
                id = t.getString("id"),
                type = runCatching { TrackType.valueOf(t.getString("type")) }
                    .getOrDefault(TrackType.VIDEO),
                name = t.optString("name", ""),
                clips = clips,
                muted = t.optBoolean("muted", false),
                hidden = t.optBoolean("hidden", false),
                locked = t.optBoolean("locked", false),
            )
        }
        return Project(
            id = root.getString("id"),
            name = root.optString("name", "Untitled"),
            version = root.optInt("version", 1),
            widthPx = root.optInt("widthPx", 1920),
            heightPx = root.optInt("heightPx", 1080),
            frameRate = root.optDouble("frameRate", 30.0),
            stylePackId = root.optString("stylePackId").takeIf { it.isNotEmpty() },
            tracks = tracks,
            createdAtEpochMs = root.optLong("createdAtEpochMs", 0L),
            updatedAtEpochMs = root.optLong("updatedAtEpochMs", 0L),
        )
    }

    private fun decodeClip(c: JSONObject): Clip {
        val transformJson = c.optJSONObject("transform")
        val audioJson = c.optJSONObject("audio")
        val colorJson = c.optJSONObject("color")
        val transitionJson = c.optJSONObject("transitionIn")
        val effects = mutableListOf<Effect>()
        val effectArray = c.optJSONArray("effects") ?: JSONArray()
        for (i in 0 until effectArray.length()) {
            val e = effectArray.getJSONObject(i)
            val paramsJson = e.optJSONObject("params")
            val params = mutableMapOf<String, String>()
            if (paramsJson != null) {
                val keys = paramsJson.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    params[key] = paramsJson.optString(key)
                }
            }
            effects += Effect(id = e.getString("id"), type = e.getString("type"), params = params)
        }
        val words = mutableListOf<CaptionWord>()
        val wordArray = c.optJSONArray("captionWords") ?: JSONArray()
        for (i in 0 until wordArray.length()) {
            val w = wordArray.getJSONObject(i)
            words += CaptionWord(
                text = w.getString("text"),
                startMs = w.optLong("startMs", 0L),
                endMs = w.optLong("endMs", 0L),
            )
        }
        return Clip(
            id = c.getString("id"),
            sourceId = c.getString("sourceId"),
            sourceInMs = c.optLong("sourceInMs", 0L),
            sourceOutMs = c.getLong("sourceOutMs"),
            startMs = c.optLong("startMs", 0L),
            speed = c.optDouble("speed", 1.0),
            createdBy = runCatching { CreatedBy.valueOf(c.optString("createdBy", "USER")) }
                .getOrDefault(CreatedBy.USER),
            locked = c.optBoolean("locked", false),
            transform = Transform(
                scale = transformJson?.optDouble("scale", 1.0) ?: 1.0,
                offsetXFraction = transformJson?.optDouble("offsetXFraction", 0.0) ?: 0.0,
                offsetYFraction = transformJson?.optDouble("offsetYFraction", 0.0) ?: 0.0,
                rotationDegrees = transformJson?.optDouble("rotationDegrees", 0.0) ?: 0.0,
                opacity = transformJson?.optDouble("opacity", 1.0) ?: 1.0,
                cropLeftFraction = transformJson?.optDouble("cropLeftFraction", 0.0) ?: 0.0,
                cropTopFraction = transformJson?.optDouble("cropTopFraction", 0.0) ?: 0.0,
                cropRightFraction = transformJson?.optDouble("cropRightFraction", 0.0) ?: 0.0,
                cropBottomFraction = transformJson?.optDouble("cropBottomFraction", 0.0) ?: 0.0,
            ),
            audio = AudioSettings(
                volume = audioJson?.optDouble("volume", 1.0) ?: 1.0,
                fadeInMs = audioJson?.optLong("fadeInMs", 0L) ?: 0L,
                fadeOutMs = audioJson?.optLong("fadeOutMs", 0L) ?: 0L,
                duckUnderVoice = audioJson?.optBoolean("duckUnderVoice", false) ?: false,
            ),
            color = ColorSettings(
                lookId = colorJson?.optString("lookId")?.takeIf { it.isNotEmpty() && it != "null" },
                exposure = colorJson?.optDouble("exposure", 0.0) ?: 0.0,
                contrast = colorJson?.optDouble("contrast", 0.0) ?: 0.0,
                saturation = colorJson?.optDouble("saturation", 0.0) ?: 0.0,
                temperature = colorJson?.optDouble("temperature", 0.0) ?: 0.0,
            ),
            effects = effects,
            transitionIn = transitionJson?.let {
                Transition(type = it.getString("type"), durationMs = it.optLong("durationMs", 0L))
            },
            text = c.optString("text").takeIf { it.isNotEmpty() },
            captionWords = words,
            motionGraphicsSceneId = c.optString("motionGraphicsSceneId").takeIf { it.isNotEmpty() },
            mgSceneJson = c.optString("mgSceneJson").takeIf { it.isNotEmpty() },
        )
    }
}
