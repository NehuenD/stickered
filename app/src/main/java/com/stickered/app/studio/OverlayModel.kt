package com.stickered.app.studio

import android.graphics.Bitmap

/**
 * Static image layer drawn on top of every animation frame.
 * Coordinates and scale are relative to the 512x512 canvas.
 */
data class ImageOverlay(
    val id: String,
    val bitmap: Bitmap,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    /** Longest side as a fraction of the 512 canvas. */
    val scale: Float = 0.45f,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
)
