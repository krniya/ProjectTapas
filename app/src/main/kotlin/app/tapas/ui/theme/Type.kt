package app.tapas.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.tapas.R

/** Gotu: a Devanagari-rooted display face, used for dates, screen titles and big numbers. */
val Gotu = FontFamily(Font(R.font.gotu_regular, FontWeight.Normal))

/** Hanken Grotesk (variable): everything else. */
val Hanken = FontFamily(
    Font(R.font.hanken_grotesk, FontWeight.Normal),
    Font(R.font.hanken_grotesk, FontWeight.Medium),
    Font(R.font.hanken_grotesk, FontWeight.SemiBold),
    Font(R.font.hanken_grotesk, FontWeight.Bold),
)

private fun display(size: Int, line: Int) = TextStyle(
    fontFamily = Gotu,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = 0.sp,
)

private fun text(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) = TextStyle(
    fontFamily = Hanken,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.em,
)

val TapasTypography = Typography(
    displayLarge = display(52, 60),
    displayMedium = display(44, 52),
    displaySmall = display(34, 42),
    headlineLarge = display(30, 38),
    headlineMedium = display(26, 34),
    headlineSmall = display(22, 30),
    titleLarge = text(20, 28, FontWeight.SemiBold),
    titleMedium = text(17, 24, FontWeight.SemiBold),
    titleSmall = text(15, 20, FontWeight.SemiBold),
    bodyLarge = text(16, 24),
    bodyMedium = text(15, 22),
    bodySmall = text(13, 18),
    labelLarge = text(14, 20, FontWeight.SemiBold, 0.01),
    labelMedium = text(13, 16, FontWeight.Medium, 0.01),
    labelSmall = text(12, 16, FontWeight.Medium, 0.02),
)

/** Tabular figures, so running timers and counters don't jitter as digits change. */
val TextStyle.tabular: TextStyle get() = copy(fontFeatureSettings = "tnum")
