package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val BukuHargaLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = OnEmeraldContainer,
    secondary = SlateSecondary,
    onSecondary = Color.White,
    secondaryContainer = SlateContainer,
    onSecondaryContainer = OnSlateContainer,
    tertiary = AmberAccent,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = OnAmberContainer,
    error = BrickRed,
    onError = Color.White,
    errorContainer = BrickContainer,
    onErrorContainer = OnBrickContainer,
    background = PaperBackground,
    onBackground = InkPrimary,
    surface = SurfaceWhite,
    onSurface = InkPrimary,
    surfaceVariant = SurfaceSubtle,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = SurfaceWhite,
    surfaceContainerLow = Color(0xFFFBFDF9),
    surfaceContainer = SurfaceSubtle,
    surfaceContainerHigh = SurfaceVariantTint,
    surfaceContainerHighest = Color(0xFFDDE3D9),
    outline = StrongBorder,
    outlineVariant = HairlineBorder
)

private val BukuHargaShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun BukuHargaTheme(
    content: @Composable () -> Unit
) {
    // Selalu menggunakan tema terang bersih ala buku kas modern sesuai pilihan pengguna.
    MaterialTheme(
        colorScheme = BukuHargaLightColorScheme,
        typography = AppTypography,
        shapes = BukuHargaShapes,
        content = content
    )
}
