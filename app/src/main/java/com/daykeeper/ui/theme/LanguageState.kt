package com.daykeeper.ui.theme

import androidx.compose.runtime.compositionLocalOf

/**
 * Global language toggle observed by every screen.
 * false (default) = English, true = Malayalam.
 */
val LocalIsMalayalam = compositionLocalOf { false }
