package com.example.familytracker.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Corner radius system strictly adhering to 16-28dp visual specification
val FamilyTrackerShapes = Shapes(
    extraSmall = RoundedCornerShape(16.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val BottomSheetTopShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

@Immutable
data class FamDimens(
    val grid0_5: Dp = 4.dp,
    val grid1: Dp = 8.dp,
    val grid1_5: Dp = 12.dp,
    val grid2: Dp = 16.dp,
    val grid3: Dp = 24.dp,
    val grid4: Dp = 32.dp,
    val grid5: Dp = 40.dp,
    val grid6: Dp = 48.dp,
    val grid7: Dp = 56.dp,
    val minTouchTarget: Dp = 48.dp,
    val buttonHeight: Dp = 56.dp,
    val radiusCard: Dp = 16.dp,
    val radiusButton: Dp = 20.dp,
    val radiusBar: Dp = 24.dp,
    val radiusSheet: Dp = 28.dp
)

val LocalFamDimens = staticCompositionLocalOf { FamDimens() }
