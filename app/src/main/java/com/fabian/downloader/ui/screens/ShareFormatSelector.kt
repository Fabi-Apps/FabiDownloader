package com.fabian.downloader.ui.screens

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.luminance
import com.fabian.downloader.R
import com.fabian.downloader.ui.components.AppIcons
import com.fabian.downloader.ui.theme.fabiColors
import java.util.Locale

data class DownloadOption(
    val id: String,
    val title: String,
    val format: String,
    val quality: String,
    val category: String,
    val sizeStr: String = ""
)

data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

fun getOptionSize(ctx: Context, option: DownloadOption, formatSizes: Map<String, Double>?): String {
    if (formatSizes == null || formatSizes.isEmpty()) return ""

    val qKey = option.quality.lowercase()
    val fKey = option.format.lowercase()

    val sizeInMb = formatSizes[option.id]
        ?: formatSizes[qKey]
        ?: formatSizes["${qKey}p"]
        ?: formatSizes["video_$qKey"]
        ?: formatSizes["video_${qKey}p"]
        ?: formatSizes["audio_$fKey"]
        ?: formatSizes.entries.find { it.key.contains(qKey, ignoreCase = true) }?.value
        ?: formatSizes.entries.find { it.key.contains(fKey, ignoreCase = true) }?.value

    if (sizeInMb != null && sizeInMb > 0.0) {
        return if (sizeInMb >= 1024.0) {
            String.format(Locale.US, "%.1f GB", sizeInMb / 1024.0)
        } else {
            ctx.getString(R.string.share_size_mb, sizeInMb)
        }
    }

    return ""
}

@Composable
fun SectionDivider(
    label: String,
    icon: ImageVector
) {
    val fColors = MaterialTheme.fabiColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fColors.textSecondary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                color = fColors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.0.sp
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = fColors.border,
            thickness = 1.dp
        )
    }
}

@Composable
fun OptionListItem(
    option: DownloadOption,
    icon: ImageVector,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val fColors = MaterialTheme.fabiColors
    val onAccentColor = if (accentColor.luminance() > 0.5f) Color(0xFF0A0A0C) else Color.White
    val animatedBgColor by animateColorAsState(
        targetValue = if (isSelected) accentColor.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(180, easing = FastOutSlowInEasing),
        label = "optionBg"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(animatedBgColor)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isSelected) accentColor else fColors.textSecondary,
            modifier = Modifier.size(22.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Text(
            text = option.title,
            color = fColors.textPrimary,
            fontSize = 15.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (option.sizeStr.isNotEmpty()) {
            Text(
                text = option.sizeStr,
                color = fColors.textSecondary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal
            )
            Spacer(modifier = Modifier.width(14.dp))
        }

        Box(
            modifier = Modifier
                .size(22.dp)
                .background(
                    color = if (isSelected) accentColor else Color.Transparent,
                    shape = CircleShape
                )
                .then(
                    if (!isSelected) Modifier.border(1.5.dp, fColors.textMuted, CircleShape) else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = null,
                    tint = onAccentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
fun FormatRow(
    option: DownloadOption,
    icon: ImageVector,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val ctx = LocalContext.current
    val fColors = MaterialTheme.fabiColors
    val onPrimaryColor = if (MaterialTheme.colorScheme.primary.luminance() > 0.5f) Color(0xFF0A0A0C) else Color.White
    val animatedBgColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "rowBg"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.30f) else Color.Transparent,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "rowBorder"
    )
    val animatedScale by animateFloatAsState(
        targetValue = if (isSelected) 1.01f else 1f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "rowScale"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(animatedBgColor)
            .border(1.dp, animatedBorderColor, RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isSelected) MaterialTheme.colorScheme.primary else fColors.textSecondary,
            modifier = Modifier.size(22.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = option.title,
                color = if (isSelected) fColors.textPrimary else fColors.textSecondary,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
            )

            if (option.sizeStr.isNotEmpty()) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = ctx.getString(R.string.share_size),
                        color = fColors.textMuted,
                        fontSize = 11.sp
                    )
                    if (option.sizeStr == "X") {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_close),
                            contentDescription = stringResource(R.string.share_not_available),
                            tint = fColors.error,
                            modifier = Modifier.size(11.dp)
                        )
                    } else {
                        Text(
                            text = option.sizeStr,
                            color = fColors.textMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .size(20.dp)
                .background(
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = CircleShape
                )
                .then(
                    if (!isSelected) Modifier.border(1.5.dp, fColors.textMuted, CircleShape) else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSelected) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_check),
                    contentDescription = null,
                    tint = onPrimaryColor,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}
