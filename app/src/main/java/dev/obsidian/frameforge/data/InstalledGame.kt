package dev.obsidian.frameforge.data

import android.graphics.drawable.Drawable

data class InstalledGame(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val detectedAsGame: Boolean
)
