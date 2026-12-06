package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Eco
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.data.location.GeoPointSnapshot
import com.example.data.model.DonationStatus
import com.example.data.model.FoodType
import com.example.data.model.NearbyDonationItem
import com.example.ui.theme.MixedAmber
import com.example.ui.theme.NonVegCrimson
import com.example.ui.theme.VegLeafGreen
import com.google.firebase.Timestamp
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

fun foodTypeColor(foodType: FoodType): Color = when (foodType) {
    FoodType.VEG -> VegLeafGreen
    FoodType.NON_VEG -> NonVegCrimson
    FoodType.MIXED -> MixedAmber
}

fun formatTimeRemaining(expiresAt: Timestamp?): String {
    val expiryMs = expiresAt?.toDate()?.time ?: return "Active"
    val diffMs = expiryMs - System.currentTimeMillis()
    if (diffMs <= 0L) return "Expired"
    val totalMinutes = diffMs / 60_000L
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours >= 24 -> "${hours / 24}d left"
        hours >= 1 -> "${hours}h ${mins}m left"
        else -> "${mins.coerceAtLeast(1)}m left"
    }
}

@Composable
fun FoodTypeBadge(foodType: FoodType, modifier: Modifier = Modifier) {
    val accent = foodTypeColor(foodType)
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = foodType.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}

@Composable
fun DonationStatusBadge(status: DonationStatus, modifier: Modifier = Modifier) {
    val (bg, fg) = when (status) {
        DonationStatus.AVAILABLE -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
        DonationStatus.CLAIMED -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
        DonationStatus.PICKED_UP -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        DonationStatus.DELIVERED -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        DonationStatus.EXPIRED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun ExpiryCountdownChip(expiresAt: Timestamp?, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Schedule,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Text(
                text = formatTimeRemaining(expiresAt),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun NearbyRadarMapCard(
    userLocation: GeoPointSnapshot,
    radiusKm: Float,
    items: List<NearbyDonationItem>,
    selectedId: String?,
    onSelectPin: (NearbyDonationItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceBg = MaterialTheme.colorScheme.surfaceContainerLowest
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = surfaceBg,
        tonalElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .height(230.dp)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            primaryColor.copy(alpha = 0.08f),
                            surfaceBg
                        )
                    )
                )
        ) {
            val widthPx = constraints.maxWidth.toFloat()
            val heightPx = constraints.maxHeight.toFloat()
            val centerX = widthPx / 2f
            val centerY = heightPx / 2f
            val maxRadiusPx = (minOf(widthPx, heightPx) / 2f) * 0.80f

            Canvas(modifier = Modifier.fillMaxSize()) {
                val ringDash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                listOf(0.35f, 0.68f, 1.0f).forEach { factor ->
                    drawCircle(
                        color = gridColor,
                        radius = maxRadiusPx * factor,
                        center = Offset(centerX, centerY),
                        style = Stroke(width = 2f, pathEffect = ringDash)
                    )
                }
                drawLine(
                    color = gridColor,
                    start = Offset(centerX - maxRadiusPx, centerY),
                    end = Offset(centerX + maxRadiusPx, centerY),
                    strokeWidth = 1.5f
                )
                drawLine(
                    color = gridColor,
                    start = Offset(centerX, centerY - maxRadiusPx),
                    end = Offset(centerX, centerY + maxRadiusPx),
                    strokeWidth = 1.5f
                )
                // User center halo + dot
                drawCircle(
                    color = primaryColor.copy(alpha = 0.18f),
                    radius = 24f,
                    center = Offset(centerX, centerY)
                )
                drawCircle(
                    color = primaryColor,
                    radius = 10f,
                    center = Offset(centerX, centerY)
                )
            }

            // Radius caption
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                Text(
                    text = "GPS Radar • ${radiusKm.roundToInt()} km",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                Text(
                    text = "${items.size} nearby",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }

            // Plot nearby food pins relative to user coordinates
            items.take(12).forEachIndexed { index, item ->
                val dLat = item.donation.pickupLatitude - userLocation.latitude
                val dLon = item.donation.pickupLongitude - userLocation.longitude
                val normalized = (item.distanceKm / radiusKm.coerceAtLeast(1f).toDouble()).coerceIn(0.14, 0.95)
                val angle = if (dLat == 0.0 && dLon == 0.0) {
                    (index * 1.1)
                } else {
                    kotlin.math.atan2(dLat, dLon)
                }
                val pinX = centerX + (cos(angle) * maxRadiusPx * normalized).toFloat()
                val pinY = centerY - (sin(angle) * maxRadiusPx * normalized).toFloat()
                val pinColor = foodTypeColor(item.donation.foodTypeEnum)
                val isSelected = selectedId == item.donation.id

                Surface(
                    shape = CircleShape,
                    color = if (isSelected) MaterialTheme.colorScheme.secondary else pinColor,
                    shadowElevation = if (isSelected) 6.dp else 2.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pinX - 36f).roundToInt(),
                                (pinY - 36f).roundToInt()
                            )
                        }
                        .size(36.dp)
                        .clickable { onSelectPin(item) }
                        .testTag("radar_pin_${item.donation.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (item.donation.foodTypeEnum == FoodType.VEG) {
                                Icons.Rounded.Eco
                            } else {
                                Icons.Rounded.Restaurant
                            },
                            contentDescription = "Pickup pin for ${item.donation.title}",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Selected pin quick callout at bottom
            val selectedItem = items.firstOrNull { it.donation.id == selectedId } ?: items.firstOrNull()
            if (selectedItem != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shape = RoundedCornerShape(14.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(10.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedItem.donation.title,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${String.format("%.1f", selectedItem.distanceKm)} km • ${selectedItem.donation.servingsCount} servings",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FoodTypeBadge(foodType = selectedItem.donation.foodTypeEnum)
                    }
                }
            }
        }
    }
}
