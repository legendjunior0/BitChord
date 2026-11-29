package com.music.bitchord.ui.player

import androidx.compose.ui.Modifier

/** Applies AETHER's randomized pixel dissolve to a whole composited layer. */
internal expect fun Modifier.aetherPixelDissolve(progress: () -> Float): Modifier
