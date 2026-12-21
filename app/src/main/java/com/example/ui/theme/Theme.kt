package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val WardColorScheme = darkColorScheme(
  primary = BrassAmber,
  onPrimary = ObsidianBlack,
  primaryContainer = BrassAmberDim,
  onPrimaryContainer = BoneWhite,
  secondary = ClinicalTeal,
  onSecondary = BoneWhite,
  secondaryContainer = ClinicalTealDim,
  onSecondaryContainer = BoneWhite,
  tertiary = BloodCrimson,
  onTertiary = BoneWhite,
  background = ObsidianBlack,
  onBackground = BoneWhite,
  surface = SlateVoid,
  onSurface = BoneWhite,
  surfaceVariant = CharcoalPanel,
  onSurfaceVariant = AshGray,
  outline = MistBorder,
  error = BloodCrimson,
  onError = BoneWhite,
)

private val WardShapes = Shapes(
  small = RoundedCornerShape(6.dp),
  medium = RoundedCornerShape(10.dp),
  large = RoundedCornerShape(16.dp),
)

@Composable
fun Ward404Theme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = WardColorScheme,
    typography = HorrorTypography,
    shapes = WardShapes,
    content = content,
  )
}
