package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val LightColors = lightColorScheme(
    primary = ClinLightPrimary,
    onPrimary = ClinLightOnPrimary,
    primaryContainer = ClinLightPrimaryContainer,
    onPrimaryContainer = ClinLightOnPrimaryContainer,
    secondary = ClinLightSecondary,
    onSecondary = ClinLightOnSecondary,
    secondaryContainer = ClinLightSecondaryContainer,
    onSecondaryContainer = ClinLightOnSecondaryContainer,
    tertiary = ClinLightTertiary,
    onTertiary = ClinLightOnTertiary,
    tertiaryContainer = ClinLightTertiaryContainer,
    onTertiaryContainer = ClinLightOnTertiaryContainer,
    background = ClinLightBackground,
    onBackground = ClinLightOnBackground,
    surface = ClinLightSurface,
    onSurface = ClinLightOnSurface,
    surfaceVariant = ClinLightSurfaceVariant,
    onSurfaceVariant = ClinLightOnSurfaceVariant,
    outline = ClinLightOutline,
    outlineVariant = ClinLightOutlineVariant,
    error = ClinLightError
)

private val DarkColors = darkColorScheme(
    primary = ClinDarkPrimary,
    onPrimary = ClinDarkOnPrimary,
    primaryContainer = ClinDarkPrimaryContainer,
    onPrimaryContainer = ClinDarkOnPrimaryContainer,
    secondary = ClinDarkSecondary,
    onSecondary = ClinDarkOnSecondary,
    secondaryContainer = ClinDarkSecondaryContainer,
    onSecondaryContainer = ClinDarkOnSecondaryContainer,
    tertiary = ClinDarkTertiary,
    onTertiary = ClinDarkOnTertiary,
    tertiaryContainer = ClinDarkTertiaryContainer,
    onTertiaryContainer = ClinDarkOnTertiaryContainer,
    background = ClinDarkBackground,
    onBackground = ClinDarkOnBackground,
    surface = ClinDarkSurface,
    onSurface = ClinDarkOnSurface,
    surfaceVariant = ClinDarkSurfaceVariant,
    onSurfaceVariant = ClinDarkOnSurfaceVariant,
    outline = ClinDarkOutline,
    outlineVariant = ClinDarkOutlineVariant,
    error = ClinDarkError
)

val ClinNoteShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ClinNoteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ClinNoteTypography,
        shapes = ClinNoteShapes,
        content = content
    )
}
