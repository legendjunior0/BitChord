package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.lyrics.LyricLine

// Desktop-only preview fallback. The Android target uses AETHER's original renderers.
@Composable
internal actual fun AetherLyricsRenderer(
    lines: List<LyricLine>,
    trackKey: String,
    position: State<Long>,
    durationMs: Long?,
    mode: LyricsPresentationMode,
    isPlaying: Boolean,
    darkBackground: Boolean,
    modifier: Modifier,
) {
    val active = lines.indexOfLast { it.timeMs <= position.value }
    Column(
        (if (darkBackground) modifier.fillMaxSize().background(Color.Black) else modifier.fillMaxSize()).padding(24.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        lines.forEachIndexed { index, line ->
            Text(
                text = line.text,
                color = Color.White.copy(alpha = if (index == active) 1f else 0.35f),
                fontFamily = if (mode == LyricsPresentationMode.HANDWRITING) FontFamily.Cursive else FontFamily.Serif,
                fontSize = if (index == active) 28.sp else 17.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
    }
}
