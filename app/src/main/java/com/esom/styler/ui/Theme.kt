package com.esom.styler.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val EsomGold = Color(0xFFC9A45C)
val EsomInk = Color(0xFF1B1A1F)
private val EsomSurface = Color(0xFF26242B)
private val EsomSurfaceHigh = Color(0xFF312E37)

private val scheme = darkColorScheme(
    primary = EsomGold,
    onPrimary = EsomInk,
    primaryContainer = Color(0xFF4A3D22),
    onPrimaryContainer = Color(0xFFF3DFB4),
    secondary = Color(0xFFD8C6A3),
    secondaryContainer = EsomSurfaceHigh,
    onSecondaryContainer = Color(0xFFEDE3D1),
    background = EsomInk,
    onBackground = Color(0xFFEDE9F0),
    surface = EsomInk,
    onSurface = Color(0xFFEDE9F0),
    surfaceVariant = EsomSurface,
    onSurfaceVariant = Color(0xFFC4BFCA),
    surfaceContainer = EsomSurface,
    surfaceContainerHigh = EsomSurfaceHigh,
    surfaceContainerLow = Color(0xFF211F25),
    outline = Color(0xFF5E5966),
    error = Color(0xFFFFB4AB),
)

private val base = Typography()
private val typography = base.copy(
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 28.sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun EsomTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}

/** Best-effort swatch for a colour name the AI returned. */
fun swatchFor(name: String): Color {
    val n = name.lowercase()
    val table = listOf(
        "navy" to 0xFF1F2A44, "black" to 0xFF111111, "white" to 0xFFF5F5F2, "ivory" to 0xFFF4EEDC,
        "cream" to 0xFFF1E6CC, "beige" to 0xFFD9C5A0, "camel" to 0xFFC19A6B, "tan" to 0xFFC8A57A,
        "khaki" to 0xFFB9AA7E, "olive" to 0xFF6B6B2E, "brown" to 0xFF6B4423, "chocolate" to 0xFF4E2E1E,
        "charcoal" to 0xFF36454F, "grey" to 0xFF8C8C8C, "gray" to 0xFF8C8C8C, "silver" to 0xFFC0C0C0,
        "burgundy" to 0xFF6D1A2A, "maroon" to 0xFF5E1A1A, "wine" to 0xFF5E1A2A, "red" to 0xFFC0392B,
        "rust" to 0xFFB7410E, "terracotta" to 0xFFC8643B, "orange" to 0xFFE67E22, "coral" to 0xFFF08070,
        "mustard" to 0xFFD4A017, "yellow" to 0xFFF1C40F, "gold" to 0xFFC9A45C, "emerald" to 0xFF1E8449,
        "forest" to 0xFF2E5939, "sage" to 0xFF9CAF88, "mint" to 0xFFA8E6CF, "green" to 0xFF27AE60,
        "teal" to 0xFF138D90, "turquoise" to 0xFF40E0D0, "sky" to 0xFF87CEEB, "denim" to 0xFF4A6A8F,
        "cobalt" to 0xFF0047AB, "royal" to 0xFF2D4FB8, "blue" to 0xFF2E86C1, "lavender" to 0xFFB9A7D9,
        "lilac" to 0xFFC8A2C8, "plum" to 0xFF6E3B6E, "purple" to 0xFF7D3C98, "blush" to 0xFFF2C6C2,
        "pink" to 0xFFE91E63, "fuchsia" to 0xFFC2185B, "taupe" to 0xFF8B7D6B, "stone" to 0xFFB8AE9C,
    )
    return table.firstOrNull { it.first in n }?.let { Color(it.second) } ?: Color(0xFF77727D)
}

@Composable
fun Swatch(name: String, size: Dp = 14.dp) {
    Box(
        Modifier
            .size(size)
            .background(swatchFor(name), CircleShape)
            .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
    )
}
