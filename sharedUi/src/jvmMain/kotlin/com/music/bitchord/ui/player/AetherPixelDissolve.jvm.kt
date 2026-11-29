package com.music.bitchord.ui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

// The desktop preview has no Android RuntimeShader; keep its transition unobtrusive.
internal actual fun Modifier.aetherPixelDissolve(progress: () -> Float): Modifier =
    graphicsLayer { alpha = progress().coerceIn(0f, 1f) }
