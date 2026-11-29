package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import com.music.bitchord.data.lyrics.LyricLine

@Composable
internal expect fun AetherLyricsRenderer(
    lines: List<LyricLine>,
    trackKey: String,
    position: State<Long>,
    durationMs: Long?,
    mode: LyricsPresentationMode,
    isPlaying: Boolean,
    darkBackground: Boolean = false,
    modifier: Modifier,
)
