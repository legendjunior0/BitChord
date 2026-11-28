# AETHER lyrics renderer attribution

BitChord's Android lyrics presentation modes include modified source from
[GHOSTxASR/AETHER](https://github.com/GHOSTxASR/AETHER), distributed under
the GNU General Public License v3.0 (GPL-3.0).

The Constellations renderer is adapted from
`app/src/main/kotlin/app/aether/ui/lyrics/Constellations.kt` and its
design-system spring and light-cross implementations.

The Handwriting / Continuous Line renderer is adapted from the AETHER files
under `app/src/main/kotlin/app/aether/ui/lyrics/line/` (including
`ContinuousLine.kt`, `InkPath.kt`, `LineComposition.kt`, `LineHand.kt`,
`LineHandGlyphs.kt`, `LineMotifs.kt`, `LinePainter.kt`,
`LinePhraseSetter.kt`, `LinePlayhead.kt`, and `LyricClock.kt`).

BitChord changes: integrated BitChord's `LyricLine` / `LyricWord` model,
adapted playback-clock input and platform integration, and retained the
AETHER animation/rendering algorithms. The original AETHER project and its
authors retain their respective copyrights. See the repository's root
`LICENSE` for the GPL-3.0 license text.
