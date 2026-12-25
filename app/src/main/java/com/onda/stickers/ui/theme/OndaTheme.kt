package com.onda.stickers.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.onda.stickers.R

// Brand palette (mirrors the README mockups).
val OndaInk = Color(0xFF17131F)
val OndaMuted = Color(0xFF6F6780)
val OndaPaper = Color(0xFFFFFDF9)
val OndaLine = Color(0xFFEFE6D9)
val OndaSoft = Color(0xFFF6F0E6)
val OndaLabel = Color(0xFFA397B4)
val OndaCoral = Color(0xFFFF5C39)
val OndaAmber = Color(0xFFFFA61E)
val OndaTeal = Color(0xFF0FA893)
val OndaTealInk = Color(0xFF0B7F6F)
val OndaTealSoft = Color(0xFFE1F6F2)
val OndaDraftBg = Color(0xFFF3EEE6)
val OndaDraftInk = Color(0xFF8C8299)
val OndaChecker = Color(0xFFF3EEE6)
val OndaChipBg = Color(0xFFF4EFE7)
val OndaChipInk = Color(0xFF5E566E)
val OndaDisabled = Color(0xFFE9E2D8)
val OndaDisabledInk = Color(0xFFA79FB5)
val OndaBarTrack = Color(0xFFF1E9DD)
val OndaSegmentIdle = Color(0xFF8E839B)
val OndaTealGradient = Brush.linearGradient(listOf(Color(0xFF12B5A1), Color(0xFF0B8E7C)))
val OndaTealBar = Brush.linearGradient(listOf(Color(0xFF12B5A1), Color(0xFF59D5BF)))
val BrandBrush = Brush.linearGradient(listOf(Color(0xFFFF4E3A), Color(0xFFFF9A1E)))

val OndaGradients: List<List<Color>> = listOf(
    listOf(Color(0xFFFF7A45), Color(0xFFFFC53D)),
    listOf(Color(0xFFFFD36E), Color(0xFFFF9F45)),
    listOf(Color(0xFF7CE0A0), Color(0xFF1CA574)),
    listOf(Color(0xFFFFA3C7), Color(0xFFF75C8E)),
    listOf(Color(0xFF9AD7FF), Color(0xFF3B82F6)),
    listOf(Color(0xFFC4B5FD), Color(0xFF8B5CF6)),
)

fun gradientBrush(index: Int): Brush {
    val pair = OndaGradients[index.mod(OndaGradients.size)]
    return Brush.linearGradient(pair)
}

private fun variableFont(resId: Int, weight: Int) = Font(
    resId,
    FontWeight(weight),
    FontStyle.Normal,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val FredokaFamily = FontFamily(
    variableFont(R.font.fredoka, 500),
    variableFont(R.font.fredoka, 600),
    variableFont(R.font.fredoka, 700),
)

val InterFamily = FontFamily(
    variableFont(R.font.inter, 400),
    variableFont(R.font.inter, 500),
    variableFont(R.font.inter, 600),
    variableFont(R.font.inter, 700),
    variableFont(R.font.inter, 800),
)

object OndaType {
    val Hero = TextStyle(
        fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp, color = OndaInk,
    )
    val Wordmark = TextStyle(
        fontFamily = FredokaFamily, fontWeight = FontWeight.Bold,
        fontSize = 26.sp, letterSpacing = (-0.6).sp, color = OndaInk,
    )
    val DialogTitle = TextStyle(
        fontFamily = FredokaFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, color = OndaInk,
    )
    val ScreenTitle = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp, letterSpacing = (-0.1).sp, color = OndaInk,
    )
    val CardTitle = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.Bold,
        fontSize = 13.sp, color = OndaInk,
    )
    val PackName = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.Bold,
        fontSize = 15.5.sp, color = OndaInk,
    )
    val Meta = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp, color = OndaMuted,
    )
    val Body = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp, lineHeight = 19.sp, color = OndaMuted,
    )
    val Small = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, color = OndaMuted,
    )
    val Label = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 10.5.sp, letterSpacing = 1.4.sp, color = OndaLabel,
    )
    val Button = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 15.5.sp, color = Color.White,
    )
    val Chip = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp, color = OndaChipInk,
    )
    val Tag = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.ExtraBold,
        fontSize = 10.5.sp, color = OndaTealInk,
    )
    val LinkBold = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.Bold,
        fontSize = 12.5.sp, color = OndaMuted,
    )
    val FieldText = TextStyle(
        fontFamily = InterFamily, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, color = OndaInk,
    )
}

private val OndaColorScheme = lightColorScheme(
    primary = OndaCoral,
    onPrimary = Color.White,
    secondary = OndaTeal,
    onSecondary = Color.White,
    background = OndaPaper,
    onBackground = OndaInk,
    surface = Color.White,
    onSurface = OndaInk,
    surfaceVariant = OndaSoft,
    onSurfaceVariant = OndaMuted,
    outline = OndaLine,
)

private val OndaM3Typography = Typography(
    bodyLarge = TextStyle(fontFamily = InterFamily, fontSize = 16.sp, lineHeight = 24.sp, color = OndaInk),
    bodyMedium = TextStyle(fontFamily = InterFamily, fontSize = 14.sp, lineHeight = 20.sp, color = OndaInk),
    bodySmall = TextStyle(fontFamily = InterFamily, fontSize = 12.sp, lineHeight = 16.sp, color = OndaMuted),
    titleMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = OndaInk),
    titleSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OndaInk),
    labelLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = OndaInk),
)

@Composable
fun OndaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OndaColorScheme,
        typography = OndaM3Typography,
        content = content,
    )
}
