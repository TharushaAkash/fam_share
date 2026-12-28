package com.example.familytracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.tabular

@Composable
fun BatteryIndicator(
    percent: Int,
    modifier: Modifier = Modifier,
    isCharging: Boolean = false
) {
    val clamped = percent.coerceIn(0, 100)
    val isLow = clamped <= 20 && !isCharging
    val ext = FamTheme.colors

    val fillTint = when {
        isCharging -> ext.live
        clamped <= 15 -> MaterialTheme.colorScheme.error
        clamped <= 30 -> ext.stale
        else -> ext.liveStrong
    }

    val containerTint = when {
        isLow -> MaterialTheme.colorScheme.errorContainer
        isCharging -> ext.liveContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }

    val textTint = when {
        isLow -> MaterialTheme.colorScheme.onErrorContainer
        isCharging -> ext.onLiveContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val shape = RoundedCornerShape(16.dp)
    val accessibilityDesc = buildString {
        append("Battery $clamped percent")
        if (isCharging) append(", charging")
        else if (isLow) append(", low battery")
    }

    Row(
        modifier = modifier
            .clip(shape)
            .background(containerTint)
            .border(
                width = 1.dp,
                color = if (isLow) MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                shape = shape
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .semantics { contentDescription = accessibilityDesc },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (isCharging) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = textTint,
                modifier = Modifier.size(14.dp)
            )
        } else if (isLow) {
            Icon(
                imageVector = Icons.Rounded.PriorityHigh,
                contentDescription = null,
                tint = textTint,
                modifier = Modifier.size(13.dp)
            )
        }

        val outlineColor = textTint.copy(alpha = 0.65f)
        Canvas(modifier = Modifier.size(width = 22.dp, height = 12.dp)) {
            val strokePx = 1.5.dp.toPx()
            val nubWidth = 2.2.dp.toPx()
            val bodyWidth = size.width - nubWidth - 1.dp.toPx()
            val bodyHeight = size.height

            drawRoundRect(
                color = outlineColor,
                topLeft = Offset.Zero,
                size = Size(bodyWidth, bodyHeight),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                style = Stroke(width = strokePx)
            )

            // Terminal nub
            drawRoundRect(
                color = outlineColor,
                topLeft = Offset(bodyWidth + 1.dp.toPx(), bodyHeight * 0.28f),
                size = Size(nubWidth, bodyHeight * 0.44f),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
            )

            // Proportional level fill
            val inset = 2.4.dp.toPx()
            val maxInnerWidth = (bodyWidth - inset * 2f).coerceAtLeast(0f)
            val fillWidth = maxInnerWidth * (clamped / 100f)
            if (fillWidth > 0.5f) {
                drawRoundRect(
                    color = fillTint,
                    topLeft = Offset(inset, inset),
                    size = Size(fillWidth, (bodyHeight - inset * 2f).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(1.6.dp.toPx(), 1.6.dp.toPx())
                )
            }
        }

        Text(
            text = "$clamped%",
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = textTint
        )
    }
}
