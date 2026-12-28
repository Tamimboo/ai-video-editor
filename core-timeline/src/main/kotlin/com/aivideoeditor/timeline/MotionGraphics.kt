package com.aivideoeditor.timeline

/**
 * Motion graphics format (MG1 in step 13, MG2/MG3 in step 15).
 * A scene is JSON data; one shared renderer draws any frame for
 * both preview and export. The AI only picks templates/parameters;
 * it never runs its own shader or code.
 *
 * Bengali text must use Android text layout and animate by word or
 * grapheme so conjuncts never break.
 */
const val MG_FORMAT_VERSION: Int = 1

data class MgScene(
    val id: String,
    val version: Int = MG_FORMAT_VERSION,
    val templateId: String,
    val durationMs: Long,
    val layers: List<MgLayer> = emptyList(),
    /** Step 15 mask: "none" | "rect" | "circle" clip for the scene. */
    val maskKind: String = "none",
    /** Step 15 2.5D camera: keyframes on scale/offsetX/offsetY. */
    val cameraKeyframes: List<MgKeyframe> = emptyList(),
)

sealed interface MgLayer {
    val id: String
    val keyframes: List<MgKeyframe>
}

data class MgTextLayer(
    override val id: String,
    val text: String,
    val fontId: String? = null,
    val sizeFraction: Double = 0.06,
    val colorArgb: Long = 0xFFFFFFFF,
    val anchorXFraction: Double = 0.5,
    val anchorYFraction: Double = 0.85,
    val animateByWord: Boolean = true,
    override val keyframes: List<MgKeyframe> = emptyList(),
) : MgLayer

data class MgShapeLayer(
    override val id: String,
    val shape: String,
    val colorArgb: Long,
    val xFraction: Double,
    val yFraction: Double,
    val widthFraction: Double,
    val heightFraction: Double,
    /** Step 15: rounded-corner radius as fraction of height. */
    val cornerFraction: Double = 0.08,
    override val keyframes: List<MgKeyframe> = emptyList(),
) : MgLayer

data class MgImageLayer(
    override val id: String,
    val sourceId: String,
    val xFraction: Double,
    val yFraction: Double,
    val widthFraction: Double,
    val heightFraction: Double,
    override val keyframes: List<MgKeyframe> = emptyList(),
) : MgLayer

data class MgLottieLayer(
    override val id: String,
    val sourceId: String,
    val xFraction: Double,
    val yFraction: Double,
    val widthFraction: Double,
    val heightFraction: Double,
    override val keyframes: List<MgKeyframe> = emptyList(),
) : MgLayer

enum class MgEasing { LINEAR, EASE_IN, EASE_OUT, EASE_IN_OUT, BOUNCE }

data class MgKeyframe(
    val atMs: Long,
    val property: String,
    val value: Double,
    val easing: MgEasing = MgEasing.EASE_IN_OUT,
)

/** Fractions of the frame kept clear of platform UI (Shorts buttons etc.). */
data class SafeArea(
    val leftFraction: Double = 0.05,
    val topFraction: Double = 0.08,
    val rightFraction: Double = 0.12,
    val bottomFraction: Double = 0.18,
)
