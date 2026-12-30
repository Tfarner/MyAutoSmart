package com.twentyfourseven.myautosmart.ui.theme

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

private val Scheme = darkColorScheme(
    primary = Color(0xFFE53935), onPrimary = Color.White,
    secondary = Color(0xFFEF5350), onSecondary = Color.Black,
    background = Color(0xFF000000), onBackground = Color.White,
    surface = Color(0xFF0A0A0A), onSurface = Color.White,
    surfaceVariant = Color(0xFF161616), onSurfaceVariant = Color(0xFFE0E0E0),
    error = Color(0xFFFF5252), onError = Color.Black,
)
private val base = Typography()
private val Type = Typography(
    bodyLarge = base.bodyLarge.copy(fontSize = 18.sp), bodyMedium = base.bodyMedium.copy(fontSize = 16.sp),
    titleLarge = base.titleLarge.copy(fontSize = 24.sp), labelLarge = base.labelLarge.copy(fontSize = 18.sp),
)

@Composable fun MyAutoSmartTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
