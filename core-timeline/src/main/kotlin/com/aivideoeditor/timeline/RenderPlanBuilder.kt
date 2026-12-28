package com.aivideoeditor.timeline

/** Builds the engine-neutral RenderPlan from a Project (step 3 contract). */
object RenderPlanBuilder {

    private fun zIndex(type: TrackType): Int = when (type) {
        TrackType.VIDEO -> 0
        TrackType.OVERLAY -> 1
        TrackType.EFFECT -> 2
        TrackType.SUBTITLE -> 3
        TrackType.VOICE -> 4
        TrackType.MUSIC -> 5
    }

    fun build(project: Project): RenderPlan {
        val layers = project.tracks
            .sortedBy { zIndex(it.type) }
            .map { track ->
                RenderLayer(
                    trackId = track.id,
                    type = track.type,
                    zIndex = zIndex(track.type),
                    muted = track.muted,
                    hidden = track.hidden,
                    segments = track.clips.sortedBy { it.startMs }.map { clip ->
                        RenderSegment(
                            clipId = clip.id,
                            sourceId = clip.sourceId,
                            sourceInMs = clip.sourceInMs,
                            sourceOutMs = clip.sourceOutMs,
                            startMs = clip.startMs,
                            endMs = clip.endMs,
                            speed = clip.speed,
                            transform = clip.transform,
                            audio = clip.audio,
                            color = clip.color,
                            effects = clip.effects,
                            transitionIn = clip.transitionIn,
                            text = clip.text,
                            captionWords = clip.captionWords,
                            motionGraphicsSceneId = clip.motionGraphicsSceneId,
                            mgSceneJson = clip.mgSceneJson,
                        )
                    },
                )
            }
        return RenderPlan(
            projectId = project.id,
            projectVersion = project.version,
            widthPx = project.widthPx,
            heightPx = project.heightPx,
            frameRate = project.frameRate,
            durationMs = project.durationMs,
            layers = layers,
            stylePackId = project.stylePackId,
        )
    }
}
