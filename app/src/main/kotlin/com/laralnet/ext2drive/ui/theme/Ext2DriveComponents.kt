package com.laralnet.ext2drive.ui.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.laralnet.ext2drive.domain.ByteFormatter
import com.laralnet.ext2drive.domain.model.ScanProgress

@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = SoftRadius.HeroCard,
    containerColor: Color = LocalSoftPalette.current.surface,
    borderColor: Color = LocalSoftPalette.current.border,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val baseModifier = modifier
        .clip(shape)
        .then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        )
    Surface(
        modifier = baseModifier,
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

data class StorageBarSegment(
    val label: String,
    val bytes: Long,
    val color: Color,
)

@Composable
fun SegmentedStorageBar(
    segments: List<StorageBarSegment>,
    totalCapacityBytes: Long,
    modifier: Modifier = Modifier,
    barHeight: Dp = 12.dp,
) {
    val palette = LocalSoftPalette.current
    val safeTotal = totalCapacityBytes.coerceAtLeast(1L)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(barHeight)
    ) {
        val gapPx = 4.dp.toPx()
        val corner = CornerRadius(barHeight.toPx() / 2f, barHeight.toPx() / 2f)
        drawRoundRect(
            color = palette.neutralSegment,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = corner,
        )

        var cursorX = 0f
        val nonZeroSegments = segments.filter { it.bytes > 0L }
        nonZeroSegments.forEachIndexed { index, segment ->
            val fraction = (segment.bytes.toFloat() / safeTotal.toFloat()).coerceIn(0.02f, 1f)
            val rawWidth = (size.width * fraction) - if (index < nonZeroSegments.lastIndex) gapPx else 0f
            val width = rawWidth.coerceAtLeast(6.dp.toPx()).coerceAtMost(size.width - cursorX)
            if (width > 1f) {
                drawRoundRect(
                    color = segment.color,
                    topLeft = Offset(cursorX, 0f),
                    size = Size(width, size.height),
                    cornerRadius = corner,
                )
                cursorX += width + gapPx
            }
        }
    }
}

@Composable
fun RadialProgressRing(
    progress: Float,
    percentageText: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    ringSize: Dp = 172.dp,
    strokeWidth: Dp = 14.dp,
    accentColor: Color = LocalSoftPalette.current.primary,
) {
    val palette = LocalSoftPalette.current
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "radialProgress",
    )

    Box(
        modifier = modifier.size(ringSize),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = strokeWidth.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                color = palette.surfaceWell,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(accentColor, palette.teal, accentColor),
                ),
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }
        val isCompactRing = ringSize <= 116.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = percentageText,
                style = (if (isCompactRing) {
                    MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                } else {
                    MaterialTheme.typography.headlineLarge
                }).copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.textPrimary,
                maxLines = 1,
            )
            Spacer(modifier = Modifier.height(if (isCompactRing) 1.dp else 2.dp))
            Text(
                text = subtitle,
                style = if (isCompactRing) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun OrbitalBackupSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    color: Color = LocalSoftPalette.current.primary,
) {
    val palette = LocalSoftPalette.current
    val transition = rememberInfiniteTransition(label = "orbitalSpinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
        ),
        label = "spinnerAngle",
    )
    val pulse by transition.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "spinnerPulse",
    )

    Canvas(modifier = modifier.size(size)) {
        val stroke = 3.5.dp.toPx()
        val inset = stroke / 2f
        val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
        drawArc(
            color = palette.surfaceWell,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke),
        )
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 115f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawArc(
            color = palette.teal,
            startAngle = angle + 195f,
            sweepAngle = 60f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
        drawCircle(
            color = color.copy(alpha = 0.22f),
            radius = (this.size.minDimension * 0.16f) * pulse,
        )
    }
}

@Composable
fun SdToCloudLoader(
    modifier: Modifier = Modifier,
) {
    val palette = LocalSoftPalette.current
    val transition = rememberInfiniteTransition(label = "sdToCloud")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
        ),
        label = "sdToCloudPhase",
    )

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(SoftRadius.Pill))
            .background(palette.surfaceWell)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.SdCard,
            contentDescription = null,
            tint = palette.primary,
            modifier = Modifier.size(20.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(4) { idx ->
                val active = ((phase * 4f).toInt() % 4) == idx
                Box(
                    modifier = Modifier
                        .size(if (active) 8.dp else 6.dp)
                        .clip(CircleShape)
                        .background(if (active) palette.teal else palette.border),
                )
            }
        }
        Icon(
            imageVector = Icons.Rounded.CloudUpload,
            contentDescription = null,
            tint = palette.teal,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun ShimmerPlaceholder(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
) {
    val palette = LocalSoftPalette.current
    val transition = rememberInfiniteTransition(label = "shimmer")
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "shimmerAlpha",
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(palette.surfaceWell.copy(alpha = alpha)),
    )
}

@Composable
fun CameraBrandBadge(
    originKey: String,
    displayLabel: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSoftPalette.current
    val (bg, fg, icon) = when (originKey.lowercase()) {
        "nikon" -> Triple(palette.amberContainer, palette.amber, Icons.Rounded.CameraAlt)
        "gopro" -> Triple(palette.primaryContainer, palette.primary, Icons.Rounded.Videocam)
        "insta360" -> Triple(palette.tealContainer, palette.teal, Icons.Rounded.Public)
        "dji" -> Triple(palette.tealContainer, palette.teal, Icons.Rounded.Videocam)
        "sony", "canon", "fujifilm" -> Triple(palette.primaryContainer, palette.primary, Icons.Rounded.CameraAlt)
        else -> Triple(palette.coralContainer, palette.coral, Icons.Rounded.SdCard)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(SoftRadius.Pill))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = displayLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(SoftRadius.Pill))
            .background(containerColor)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = contentColor,
        )
    }
}

@Composable
fun EmptyStateIllustration(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val palette = LocalSoftPalette.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(palette.primaryContainer)
                .border(1.dp, palette.border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.primary,
                modifier = Modifier.size(34.dp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = palette.textPrimary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
        )
        if (action != null) {
            Spacer(modifier = Modifier.height(16.dp))
            action()
        }
    }
}

@Composable
fun Ext2DriveSplashOverlay(
    visible: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSoftPalette.current
    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(380)),
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.canvas),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(26.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(palette.primary, palette.teal),
                            ),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(44.dp),
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
                Text(
                    text = "Ext2Drive",
                    style = MaterialTheme.typography.headlineLarge,
                    color = palette.textPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Respaldos suaves de tu tarjeta SD a Google Drive",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                )
                Spacer(modifier = Modifier.height(22.dp))
                SdToCloudLoader()
            }
        }
    }
}

@Composable
fun FolderScanProgressCard(
    scanProgress: ScanProgress?,
    fallbackLabel: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalSoftPalette.current
    val progress = scanProgress ?: ScanProgress(deviceLabel = fallbackLabel, percentage = 0)
    val animatedFraction by animateFloatAsState(
        targetValue = progress.fraction,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "scanFraction",
    )

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OrbitalBackupSpinner(size = 42.dp)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Analizando ${progress.deviceLabel}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (progress.currentPath.isNotBlank()) {
                        "Leyendo: ${progress.currentPath}"
                    } else {
                        "Explorando carpetas y clasificando archivos..."
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    color = palette.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = "${progress.percentage}%",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFamily,
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.primary,
            )
        }

        if (progress.percentage == 0 && progress.filesFound == 0 && progress.foldersScanned == 0) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(SoftRadius.Pill)),
                color = palette.primary,
                trackColor = palette.surfaceWell,
                strokeCap = StrokeCap.Round,
            )
        } else {
            LinearProgressIndicator(
                progress = { animatedFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(SoftRadius.Pill)),
                color = palette.primary,
                trackColor = palette.surfaceWell,
                strokeCap = StrokeCap.Round,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatusPill(
                text = "${progress.filesFound} archivos",
                containerColor = palette.primaryContainer,
                contentColor = palette.primary,
            )
            StatusPill(
                text = ByteFormatter.formatBytes(progress.totalBytesFound),
                containerColor = palette.tealContainer,
                contentColor = palette.teal,
            )
            StatusPill(
                text = "${progress.foldersScanned}/${progress.totalFoldersDiscovered} carpetas",
                containerColor = palette.surfaceWell,
                contentColor = palette.textSecondary,
            )
        }
    }
}
