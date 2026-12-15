package com.knucklescan.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Monochrome theme: pure black, white, and functional grays only.
// No accent color, no gradients, no glow. Light and dark are inversions
// of the same scale. System typeface; hierarchy comes from size and weight.

// Light: paper background, ink text.
private val Ink = Color(0xFF000000)
private val Paper = Color(0xFFFFFFFF)
private val Wash = Color(0xFFF2F2F2)
private val Hairline = Color(0xFFD9D9D9)
private val SecondaryLight = Color(0xFF595959)

// Dark: inverted paper.
private val PaperDark = Color(0xFF000000)
private val InkDark = Color(0xFFFFFFFF)
private val WashDark = Color(0xFF141414)
private val HairlineDark = Color(0xFF2E2E2E)
private val SecondaryDark = Color(0xFFA6A6A6)

val KnuckleLightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Paper,
    secondary = SecondaryLight,
    onSecondary = Paper,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Wash,
    onSurfaceVariant = SecondaryLight,
    outline = Hairline,
    outlineVariant = Hairline,
    error = Ink,
    onError = Paper,
)

val KnuckleDarkColors = darkColorScheme(
    primary = InkDark,
    onPrimary = PaperDark,
    secondary = SecondaryDark,
    onSecondary = PaperDark,
    background = PaperDark,
    onBackground = InkDark,
    surface = PaperDark,
    onSurface = InkDark,
    surfaceVariant = WashDark,
    onSurfaceVariant = SecondaryDark,
    outline = HairlineDark,
    outlineVariant = HairlineDark,
    error = InkDark,
    onError = PaperDark,
)

// Varying radii on purpose: sharp chips, slight buttons, larger sheets.
val KnuckleShapes = Shapes(
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(4.dp),
    large = RoundedCornerShape(8.dp),
)

// Plain hierarchy: one title size, one body, one metadata line.
val KnuckleTypography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp),
)
