package org.melos.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.melos.music.core.model.AudioQuality
import org.melos.music.core.model.AudioSourceType
import org.melos.music.ui.theme.MelosGoldHiRes
import org.melos.music.ui.theme.MelosGreenLossless

@Composable
fun SourceQualityBadge(
    quality: AudioQuality,
    sourceType: AudioSourceType,
    modifier: Modifier = Modifier
) {
    val (badgeBg, badgeBorder, badgeText) = when {
        quality.isHiRes -> Triple(
            MelosGoldHiRes.copy(alpha = 0.12f),
            MelosGoldHiRes.copy(alpha = 0.4f),
            MelosGoldHiRes
        )
        quality.isLossless -> Triple(
            MelosGreenLossless.copy(alpha = 0.12f),
            MelosGreenLossless.copy(alpha = 0.4f),
            MelosGreenLossless
        )
        sourceType == AudioSourceType.PUBLIC_DOMAIN || sourceType == AudioSourceType.CREATIVE_COMMONS -> Triple(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            MaterialTheme.colorScheme.primary
        )
        else -> Triple(
            Color.White.copy(alpha = 0.05f),
            Color.White.copy(alpha = 0.15f),
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Box(
        modifier = modifier
            .background(badgeBg, RoundedCornerShape(4.dp))
            .border(0.5.dp, badgeBorder, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = quality.summary,
            style = MaterialTheme.typography.labelSmall,
            color = badgeText
        )
    }
}
