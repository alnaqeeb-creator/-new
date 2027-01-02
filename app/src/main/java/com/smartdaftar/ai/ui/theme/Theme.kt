package com.smartdaftar.ai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import com.smartdaftar.ai.data.prefs.ThemeMode

data class FinanceColors(
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val debtLent: Color,
    val debtLentContainer: Color,
    val debtBorrowed: Color,
    val debtBorrowedContainer: Color,
    val repayment: Color,
    val repaymentContainer: Color,
    val gold: Color,
    val goldContainer: Color,
    val cardBorder: Color,
    val heroStart: Color,
    val heroEnd: Color
)

private val LightFinanceColors = FinanceColors(
    income = Color(0xFF0E8A56),
    incomeContainer = Color(0xFFD8F5E7),
    expense = Color(0xFFC84336),
    expenseContainer = Color(0xFFFCE5E2),
    debtLent = Color(0xFF0A7A8C),
    debtLentContainer = Color(0xFFD6F1F5),
    debtBorrowed = Color(0xFFB85A18),
    debtBorrowedContainer = Color(0xFFFCEBD9),
    repayment = Color(0xFF4658B8),
    repaymentContainer = Color(0xFFE3E7FA),
    gold = Color(0xFFC48A1A),
    goldContainer = Color(0xFFFCF0D4),
    cardBorder = Color(0xFFE2E5E0),
    heroStart = Color(0xFF0B6E5B),
    heroEnd = Color(0xFF07493C)
)

private val DarkFinanceColors = FinanceColors(
    income = Color(0xFF4ADE99),
    incomeContainer = Color(0xFF0E3D2A),
    expense = Color(0xFFF88477),
    expenseContainer = Color(0xFF4A1F1A),
    debtLent = Color(0xFF52CFE4),
    debtLentContainer = Color(0xFF0D3840),
    debtBorrowed = Color(0xFFF6A45C),
    debtBorrowedContainer = Color(0xFF452910),
    repayment = Color(0xFF93A5FA),
    repaymentContainer = Color(0xFF1F2752),
    gold = Color(0xFFF2C15A),
    goldContainer = Color(0xFF42310E),
    cardBorder = Color(0xFF283934),
    heroStart = Color(0xFF0F5E4F),
    heroEnd = Color(0xFF082D26)
)

val LocalFinanceColors = staticCompositionLocalOf { LightFinanceColors }

private val LightColorScheme = lightColorScheme(
    primary = Color(0xFF0B6E5B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD2EFE7),
    onPrimaryContainer = Color(0xFF05382E),
    secondary = Color(0xFF4658B8),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3E7FA),
    onSecondaryContainer = Color(0xFF1B255E),
    tertiary = Color(0xFFC48A1A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFCF0D4),
    onTertiaryContainer = Color(0xFF4A3306),
    background = Color(0xFFF5F6F3),
    onBackground = Color(0xFF15211E),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF15211E),
    surfaceVariant = Color(0xFFECEFE9),
    onSurfaceVariant = Color(0xFF52635D),
    outline = Color(0xFFD0D6D1),
    error = Color(0xFFC84336),
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = Color(0xFF4CD6B7),
    onPrimary = Color(0xFF04382C),
    primaryContainer = Color(0xFF0D4E41),
    onPrimaryContainer = Color(0xFFCCF5EA),
    secondary = Color(0xFF93A5FA),
    onSecondary = Color(0xFF111A4C),
    secondaryContainer = Color(0xFF1F2752),
    onSecondaryContainer = Color(0xFFDCE2FF),
    tertiary = Color(0xFFF2C15A),
    onTertiary = Color(0xFF3E2904),
    tertiaryContainer = Color(0xFF42310E),
    onTertiaryContainer = Color(0xFFFCE7B8),
    background = Color(0xFF0C1412),
    onBackground = Color(0xFFEDF3F1),
    surface = Color(0xFF14201D),
    onSurface = Color(0xFFEDF3F1),
    surfaceVariant = Color(0xFF1C2B27),
    onSurfaceVariant = Color(0xFF9FB0AA),
    outline = Color(0xFF2B3E38),
    error = Color(0xFFF88477),
    onError = Color(0xFF4D110C)
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 30.sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

@Composable
fun SmartDaftarTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colors = if (dark) DarkColorScheme else LightColorScheme
    val finance = if (dark) DarkFinanceColors else LightFinanceColors

    CompositionLocalProvider(
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalFinanceColors provides finance
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = AppTypography,
            content = content
        )
    }
}
