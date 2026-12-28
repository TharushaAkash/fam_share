package com.example.familytracker.ui.theme

import android.animation.ValueAnimator
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode

object FamMotion {
    const val QuickMs = 200
    const val StandardMs = 260
    const val EmphasizedMs = 340

    fun <T> sheetSpring(reduceMotion: Boolean): AnimationSpec<T> =
        if (reduceMotion) snap()
        else spring(
            dampingRatio = 0.84f,
            stiffness = Spring.StiffnessMediumLow
        )

    fun <T> glideSpec(reduceMotion: Boolean, durationMs: Int = EmphasizedMs): AnimationSpec<T> =
        if (reduceMotion) snap()
        else tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
}

/**
 * Checks Android's system-wide "Remove animations" / Animator duration scale accessibility setting.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    if (LocalInspectionMode.current) return false
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f)
        scale == 0f || !ValueAnimator.areAnimatorsEnabled()
    }
}
