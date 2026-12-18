package com.kioskremote.bthid.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 甜蜜蘇打 Design System（依 SODA_UI_SPEC 1.0）。
 * 畫面只取用這裡的語意名稱，不直接寫色碼。
 */
@Immutable
data class SodaColors(
    val background: Color,
    val surface: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val border: Color,
    /** 文字操作、選中分頁、游標。 */
    val action: Color,
    val header: Color,
    /** 齒輪底色：加深頁首，讓白色圖示對比足夠。 */
    val headerIcon: Color,
    val primary: Color,
    val dashedBorder: Color,
    /** 只用在真正的錯誤。 */
    val error: Color,
    val isDark: Boolean,
) {
    val onHeader: Color get() = Color.White
    val onPrimary: Color get() = Color(0xFF172219)
    val onAction: Color get() = if (isDark) background else Color.White
    val pressed: Color get() = action.copy(alpha = 0.20f).compositeOver(surface)
}

private val Light = SodaColors(
    background = Color(0xFFF5F8F6),
    surface = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF182720),
    textSecondary = Color(0xFF596B62),
    border = Color(0xFFDAE3DD),
    action = Color(0xFF007641),
    header = Color(0xFF03AD4F),
    headerIcon = Color(0xFF027F3A),
    primary = Color(0xFFFFE600),
    dashedBorder = Color(0xFF9CAFA4),
    error = Color(0xFFB3261E),
    isDark = false,
)

private val Dark = SodaColors(
    background = Color(0xFF101714),
    surface = Color(0xFF1B2621),
    textPrimary = Color(0xFFF2FAF5),
    textSecondary = Color(0xFFADC1B6),
    border = Color(0xFF34443C),
    action = Color(0xFF63E59A),
    header = Color(0xFF183C2B),
    headerIcon = Color(0xFF183C2B),
    primary = Color(0xFFFFE600),
    dashedBorder = Color(0xFF9CAFA4),
    error = Color(0xFFFFB4AB),
    isDark = true,
)

object SodaDimens {
    val contentMargin = 18.dp
    val headerHeight = 58.dp
    val keyHeight = 43.dp
    val keyGap = 7.dp
    val minTouch = 48.dp
    val cardGap = 12.dp
    val cardHeight = 132.dp
    val mouseRowHeight = 58.dp
}

object SodaShapes {
    val panel = RoundedCornerShape(21.dp)
    val card = RoundedCornerShape(17.dp)
    val button = RoundedCornerShape(13.dp)
    val key = RoundedCornerShape(12.dp)
    /** 完整鍵盤的窄鍵。 */
    val smallKey = RoundedCornerShape(8.dp)
}

object SodaType {
    val status = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 17.sp)
    val hint = TextStyle(fontSize = 13.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium)
    val link = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val tab = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    val key = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val input = TextStyle(fontSize = 14.sp)
    val shortcut = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
}

private val LocalSodaColors = staticCompositionLocalOf { Light }

object Soda {
    val colors: SodaColors
        @Composable @ReadOnlyComposable get() = LocalSodaColors.current
}

@Composable
fun KioskRemoteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val c = if (darkTheme) Dark else Light
    // 對話框、選單、開關等 Material 元件也吃同一組色票
    val base = if (darkTheme) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = c.action,
        onPrimary = c.onAction,
        primaryContainer = c.pressed,
        onPrimaryContainer = c.textPrimary,
        secondary = c.action,
        onSecondary = c.onAction,
        secondaryContainer = c.pressed,
        onSecondaryContainer = c.textPrimary,
        tertiary = c.action,
        onTertiary = c.onAction,
        tertiaryContainer = c.pressed,
        onTertiaryContainer = c.textPrimary,
        background = c.background,
        onBackground = c.textPrimary,
        surface = c.background,
        onSurface = c.textPrimary,
        surfaceVariant = c.surface,
        onSurfaceVariant = c.textSecondary,
        surfaceTint = c.surface,
        surfaceBright = c.surface,
        surfaceDim = c.background,
        surfaceContainerLowest = c.surface,
        surfaceContainerLow = c.surface,
        surfaceContainer = c.surface,
        surfaceContainerHigh = c.surface,
        surfaceContainerHighest = c.border,
        outline = c.textSecondary,
        outlineVariant = c.border,
        error = c.error,
    )
    val shapes = Shapes(
        extraSmall = SodaShapes.key,
        small = SodaShapes.key,
        medium = SodaShapes.card,
        large = SodaShapes.panel,
        extraLarge = SodaShapes.panel,
    )
    CompositionLocalProvider(LocalSodaColors provides c) {
        MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
    }
}
