package com.luna.cycletracker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.luna.cycletracker.model.AppMode
import com.luna.cycletracker.model.CyclePhase
import com.luna.cycletracker.ui.MainUiState
import com.luna.cycletracker.ui.theme.PaperCard
import com.luna.cycletracker.ui.theme.phaseAccentColor
import java.time.format.DateTimeFormatter

private val heroDateFormatter = DateTimeFormatter.ofPattern("EEEE, MMM d")
private val compactDateFormatter = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun HomeScreen(
    state: MainUiState,
    onPeriodStartedToday: () -> Unit,
    onPeriodEndedToday: () -> Unit,
    onOpenAddEntry: () -> Unit,
    onSyncNow: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prediction = state.prediction
    val isPartnerMode = state.appMode == AppMode.PARTNER_VIEW_ONLY
    val ongoingPeriod = state.periods.firstOrNull { it.isOngoing }
    val phaseColor = phaseAccentColor(prediction.currentPhase)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Partner View-Only banner
        if (isPartnerMode) {
            PaperCard(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Visibility,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (state.partnerOwnerName.isNotBlank()) {
                                "Viewing ${state.partnerOwnerName}'s Cycle"
                            } else {
                                "Partner Cycle View"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "View-only access via shared calendar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    IconButton(onClick = onSyncNow, enabled = !state.isSyncing) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = "Refresh partner view",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        // Subtle OTA update banner
        state.availableUpdate?.let { release ->
            PaperCard(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                borderColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.4f),
                contentPadding = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.SystemUpdate,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update available: ${release.versionName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        if (state.isDownloadingUpdate) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { state.downloadProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            Text(
                                text = release.releaseNotes.lineSequence().firstOrNull().orEmpty()
                                    .ifBlank { "Tap to download and install." },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }
                    if (!state.isDownloadingUpdate) {
                        TextButton(onClick = onDownloadUpdate) {
                            Text("Update", color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                        IconButton(onClick = onDismissUpdate) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Dismiss update",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Hero Cycle Phase Card
        PaperCard(contentPadding = 22.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(phaseColor)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (prediction.currentCycleDay != null) {
                            "Cycle Day ${prediction.currentCycleDay}"
                        } else {
                            "Getting Started"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (prediction.isIrregular) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "High variability",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = prediction.currentPhase.displayName,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = prediction.currentPhase.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (prediction.currentPhase != CyclePhase.UNKNOWN) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = prediction.currentPhase.guidance,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                )

                Spacer(Modifier.height(18.dp))

                CycleProgressStrip(
                    currentDay = prediction.currentCycleDay ?: 1,
                    menstrualEnd = prediction.phaseRanges.menstrualEndDay,
                    follicularEnd = prediction.phaseRanges.follicularEndDay,
                    ovulatoryEnd = prediction.phaseRanges.ovulatoryEndDay,
                    totalDays = prediction.phaseRanges.totalDays
                )
            }
        }

        // Next Period Prediction Card
        PaperCard(contentPadding = 22.dp) {
            Text(
                text = "Next Period Estimate",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(8.dp))

            if (prediction.nextPeriodStart != null) {
                val headline = when {
                    prediction.isLate -> "${prediction.daysLate} day${if (prediction.daysLate == 1) "" else "s"} past usual"
                    prediction.daysUntilNextPeriod == 0 -> "Expected today"
                    else -> "In ${prediction.daysUntilNextPeriod} day${if (prediction.daysUntilNextPeriod == 1) "" else "s"}"
                }

                Text(
                    text = headline,
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary
                )

                Spacer(Modifier.height(4.dp))

                Text(
                    text = prediction.nextPeriodStart.format(heroDateFormatter),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(Modifier.height(10.dp))

                if (prediction.isLate && prediction.updatedLateWindowStart != null && prediction.updatedLateWindowEnd != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = "Updated estimate: ${prediction.updatedLateWindowStart.format(compactDateFormatter)} – ${prediction.updatedLateWindowEnd.format(compactDateFormatter)}. Cycle variation is common.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                } else if (prediction.windowStart != null && prediction.windowEnd != null) {
                    Text(
                        text = "Likely window: ${prediction.windowStart.format(compactDateFormatter)} – ${prediction.windowEnd.format(compactDateFormatter)} (±${prediction.confidenceDays} days)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    MiniMetric(label = "Est. cycle", value = "${prediction.predictedCycleLength} days", modifier = Modifier.weight(1f))
                    MiniMetric(label = "Est. duration", value = "${prediction.predictedPeriodDuration} days", modifier = Modifier.weight(1f))
                    MiniMetric(label = "Cycles used", value = "${prediction.cyclesUsedCount}", modifier = Modifier.weight(1f))
                }

                if (prediction.outliersExcludedCount > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${prediction.outliersExcludedCount} outlier/probable missed-log gap${if (prediction.outliersExcludedCount == 1) "" else "s"} excluded automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            } else {
                Text(
                    text = "No logs yet",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isPartnerMode) {
                        "Once your partner logs their first period, cycle estimates will appear here."
                    } else {
                        "Log your last period (or add past cycles) to unlock personalized forecasts based on your history."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Quick Actions (Owner Mode ONLY)
        if (!isPartnerMode) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (ongoingPeriod != null) {
                    Button(
                        onClick = onPeriodEndedToday,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Period Ended Today (Day ${ongoingPeriod.durationDays()})",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    Button(
                        onClick = onPeriodStartedToday,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(Icons.Outlined.WaterDrop, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Period Started Today", style = MaterialTheme.typography.labelLarge)
                    }
                }

                OutlinedButton(
                    onClick = onOpenAddEntry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add Past / Detailed Entry", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun CycleProgressStrip(
    currentDay: Int,
    menstrualEnd: Int,
    follicularEnd: Int,
    ovulatoryEnd: Int,
    totalDays: Int
) {
    val safeTotal = totalDays.coerceAtLeast(1)
    val clampedDay = currentDay.coerceIn(1, safeTotal)

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val mWeight = menstrualEnd.coerceAtLeast(1).toFloat()
            val fWeight = (follicularEnd - menstrualEnd).coerceAtLeast(1).toFloat()
            val oWeight = (ovulatoryEnd - follicularEnd).coerceAtLeast(1).toFloat()
            val lWeight = (safeTotal - ovulatoryEnd).coerceAtLeast(1).toFloat()

            Box(
                Modifier
                    .weight(mWeight)
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = if (clampedDay <= menstrualEnd) 0.95f else 0.35f))
            )
            Box(
                Modifier
                    .weight(fWeight)
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.secondary.copy(alpha = if (clampedDay in (menstrualEnd + 1)..follicularEnd) 0.95f else 0.35f))
            )
            Box(
                Modifier
                    .weight(oWeight)
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = if (clampedDay in (follicularEnd + 1)..ovulatoryEnd) 0.95f else 0.35f))
            )
            Box(
                Modifier
                    .weight(lWeight)
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (clampedDay > ovulatoryEnd) 0.75f else 0.22f))
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Menstrual", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Follicular", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Ovulatory", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Luteal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MiniMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
