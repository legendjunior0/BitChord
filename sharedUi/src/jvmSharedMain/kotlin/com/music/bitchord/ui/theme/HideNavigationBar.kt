package com.music.bitchord.ui.theme

import androidx.compose.runtime.Composable

/**
 * Hides only the Android navigation bar while an immersive lyrics dialog is
 * visible. Desktop platforms intentionally implement this as a no-op.
 */
@Composable
expect fun HideNavigationBar(hidden: Boolean)
