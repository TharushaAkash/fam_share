package com.example.familytracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationDisabled
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.familytracker.ui.theme.FamTheme

enum class BannerTone {
    INFO,
    WARNING,
    OFFLINE,
    PAUSED,
    ERROR
}

@Composable
fun StatusBanner(
    title: String,
    subtitle: String,
    tone: BannerTone,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val ext = FamTheme.colors
    val (container, content, borderTint, defaultIcon) = when (tone) {
        BannerTone.INFO -> Quad(
            ext.accentContainer,
            ext.onAccentContainer,
            ext.accent.copy(alpha = 0.35f),
            Icons.Rounded.Info
        )
        BannerTone.WARNING -> Quad(
            ext.staleContainer,
            ext.onStaleContainer,
            ext.stale.copy(alpha = 0.45f),
            Icons.Rounded.LocationDisabled
        )
        BannerTone.OFFLINE -> Quad(
            ext.offlineContainer,
            ext.onOfflineContainer,
            ext.offline.copy(alpha = 0.45f),
            Icons.Rounded.CloudOff
        )
        BannerTone.PAUSED -> Quad(
            ext.staleContainer,
            ext.onStaleContainer,
            ext.stale.copy(alpha = 0.4f),
            Icons.Rounded.PauseCircle
        )
        BannerTone.ERROR -> Quad(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
            Icons.Rounded.ErrorOutline
        )
    }

    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(4.dp, shape, ambientColor = ext.softShadow, spotColor = ext.softShadow)
            .clip(shape)
            .border(1.dp, borderTint, shape),
        color = container,
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(content.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon ?: defaultIcon,
                    contentDescription = null,
                    tint = content,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = content
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.86f)
                )
            }

            if (actionLabel != null && onActionClick != null) {
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(content.copy(alpha = 0.14f))
                        .clickable(onClick = onActionClick)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = content
                    )
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
