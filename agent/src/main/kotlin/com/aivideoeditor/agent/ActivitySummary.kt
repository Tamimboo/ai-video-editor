package com.aivideoeditor.agent

import com.aivideoeditor.timeline.Clip
import com.aivideoeditor.timeline.Project
import com.aivideoeditor.timeline.TimelineEvent

/**
 * Step 12: human-readable summaries for the AI Activity feed and
 * before/after comparison (pure Kotlin, unit-tested). Original code;
 * AbsentMotion ideas only, nothing copied.
 */
object ActivitySummary {

    fun clipSummary(clip: Clip?): String {
        if (clip == null) return "—"
        val text = clip.text?.takeIf { it.isNotBlank() }?.let { " \"${it.take(30)}\"" } ?: ""
        return "${clip.startMs / 1000.0}s–${clip.endMs / 1000.0}s$text"
    }

    fun eventSummary(event: TimelineEvent): String {
        val reason = event.reason?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
        val confidence = event.confidence?.let { " ${(it * 100).toInt()}%" } ?: ""
        return "${event.type.name} ${event.status.name}$confidence: " +
            "${clipSummary(event.before)} → ${clipSummary(event.after)}$reason"
    }

    fun projectSummary(project: Project): String {
        val clips = project.tracks.sumOf { it.clips.size }
        val perTrack = project.tracks
            .filter { it.clips.isNotEmpty() }
            .joinToString(", ") { "${it.type.name} ${it.clips.size}" }
        return "দৈর্ঘ্য ${project.durationMs / 1000.0}s, clip $clips" +
            if (perTrack.isEmpty()) "" else " ($perTrack)"
    }

    /** Side-by-side before/after line for the compare view. */
    fun diffSummary(before: Project, after: Project): String {
        val deltaSec = (after.durationMs - before.durationMs) / 1000.0
        val sign = if (deltaSec > 0) "+" else ""
        return "আগে: ${projectSummary(before)}\n" +
            "পরে: ${projectSummary(after)}\n" +
            "দৈর্ঘ্য বদল: $sign${deltaSec}s"
    }
}
