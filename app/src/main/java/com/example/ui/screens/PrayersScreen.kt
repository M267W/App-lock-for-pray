package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DailyPrayer
import com.example.data.LocaleHelper
import com.example.data.PendingPrayerState
import com.example.data.PrayerCalculator
import com.example.data.PrayerScheduleItem
import com.example.data.db.PrayerLogEntity
import com.example.ui.MainUiState
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberSoft
import com.example.ui.theme.ForestDeep
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.MintContainer
import com.example.ui.theme.MintSoft
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun PrayersScreen(
    state: MainUiState,
    onRefreshLocation: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenAppsTab: () -> Unit,
    onRequestConfirmPrayer: (PendingPrayerState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val locale = LocaleHelper.resolveLocale(state.settings.language)
    val dateFormat = SimpleDateFormat("EEE, d MMM", locale)
    val todayLabel = dateFormat.format(Date(state.nowMillis))

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // App Title Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = todayLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Silent badge
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (state.blockedCount > 0) {
                                stringResource(R.string.apps_select_count, state.blockedCount)
                            } else {
                                stringResource(R.string.status_all_clear)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        // Hero Banner (Blocking Active OR Next Prayer)
        item {
            val pending = state.pendingPrayer
            if (pending != null) {
                ActiveBlockingHeroCard(
                    pending = pending,
                    locale = locale,
                    blockedCount = state.blockedCount,
                    onConfirm = { onRequestConfirmPrayer(pending) },
                )
            } else {
                NextPrayerHeroCard(
                    state = state,
                    locale = locale,
                    onRefreshLocation = onRefreshLocation,
                    onOpenAppsTab = onOpenAppsTab,
                )
            }
        }

        // Setup incomplete subtle reminder
        if (!state.permissions.coreGranted) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AmberContainer,
                    border = BorderStroke(1.dp, AmberSoft.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = AmberSoft,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.status_setup_incomplete),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF5A3C0F),
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onOpenSetup,
                            modifier = Modifier.testTag("open_setup_banner_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.status_open_setup),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color(0xFF5A3C0F),
                            )
                        }
                    }
                }
            }
        }

        // Today's 5 daily prayers
        val schedule = state.daySchedule
        if (schedule != null) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.today_prayers_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    // Subtle Sunrise reference
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WbSunny,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "${stringResource(R.string.prayer_sunrise)} ${PrayerCalculator.formatClock(schedule.sunriseMillis, locale)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            items(schedule.items, key = { "${it.dateKey}_${it.prayer.key}" }) { item ->
                PrayerRowCard(
                    item = item,
                    locale = locale,
                    onConfirm = {
                        onRequestConfirmPrayer(
                            PendingPrayerState(item.prayer, item.dateKey, item.timeMillis)
                        )
                    },
                )
            }
        }

        // Recent Confirmations
        item {
            Text(
                text = stringResource(R.string.recent_history_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp),
            )
        }

        if (state.recentLogs.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.no_history_yet),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        } else {
            items(state.recentLogs.take(5), key = { it.id }) { log ->
                HistoryLogRow(log = log, locale = locale)
            }
        }

        item {
            Text(
                text = stringResource(R.string.no_sound_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun ActiveBlockingHeroCard(
    pending: PendingPrayerState,
    locale: java.util.Locale,
    blockedCount: Int,
    onConfirm: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = ForestDeep,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_overlay_arch_1797811365084),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                alpha = 0.55f,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MintSoft,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.status_blocking_active),
                        style = MaterialTheme.typography.labelLarge,
                        color = MintSoft,
                    )
                }

                Text(
                    text = stringResource(pending.prayer.labelRes),
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White,
                )

                Text(
                    text = "${stringResource(R.string.blocked_since, PrayerCalculator.formatClock(pending.scheduledTimeMillis, locale))} · ${
                        if (blockedCount > 0) stringResource(R.string.status_apps_blocked_count, blockedCount)
                        else stringResource(R.string.status_no_apps_selected)
                    }",
                    style = MaterialTheme.typography.bodySmall,
                    color = MintContainer.copy(alpha = 0.9f),
                )

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintContainer,
                        contentColor = ForestDeep,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("hero_confirm_prayer_button"),
                ) {
                    Text(
                        text = stringResource(R.string.status_confirm_now),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }
    }
}

@Composable
private fun NextPrayerHeroCard(
    state: MainUiState,
    locale: java.util.Locale,
    onRefreshLocation: () -> Unit,
    onOpenAppsTab: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = R.drawable.img_prayer_banner_1797811351087),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                alpha = 0.85f,
            )
            // Gentle left scrim for guaranteed high-contrast legibility
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color(0xFFF1F7F2).copy(alpha = 0.94f),
                            0.62f to Color(0xFFF1F7F2).copy(alpha = 0.78f),
                            1f to Color(0xFFF1F7F2).copy(alpha = 0.15f),
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!state.settings.hasLocation) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MyLocation,
                            contentDescription = null,
                            tint = ForestPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.status_all_clear),
                            style = MaterialTheme.typography.labelLarge,
                            color = ForestPrimary,
                        )
                    }
                    Text(
                        text = stringResource(R.string.status_location_needed),
                        style = MaterialTheme.typography.titleMedium,
                        color = ForestDeep,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    FilledTonalButton(
                        onClick = onRefreshLocation,
                        enabled = !state.isRefreshingLocation,
                        modifier = Modifier.testTag("hero_refresh_location_button"),
                    ) {
                        if (state.isRefreshingLocation) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(text = stringResource(R.string.status_refresh_location))
                    }
                } else {
                    val next = state.nextPrayerStart
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LockOpen,
                            contentDescription = null,
                            tint = ForestPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = stringResource(R.string.status_next_prayer),
                            style = MaterialTheme.typography.labelLarge,
                            color = ForestPrimary,
                        )
                    }
                    if (next != null) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = stringResource(next.prayer.labelRes),
                                style = MaterialTheme.typography.headlineLarge,
                                color = ForestDeep,
                            )
                            Text(
                                text = PrayerCalculator.formatClock(next.scheduledTimeMillis, locale),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                                color = ForestPrimary,
                            )
                        }
                        Text(
                            text = stringResource(
                                R.string.in_time_prefix,
                                PrayerCalculator.formatDurationUntil(next.scheduledTimeMillis, state.nowMillis),
                            ),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = ForestPrimary,
                        )
                    }
                    if (state.blockedCount == 0) {
                        TextButton(
                            onClick = onOpenAppsTab,
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.status_no_apps_selected) + " →",
                                style = MaterialTheme.typography.labelMedium,
                                color = ForestPrimary,
                            )
                        }
                    } else {
                        Text(
                            text = stringResource(R.string.status_apps_blocked_count, state.blockedCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = ForestDeep.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrayerRowCard(
    item: PrayerScheduleItem,
    locale: java.util.Locale,
    onConfirm: () -> Unit,
) {
    val bgColor = when {
        item.isPending -> MaterialTheme.colorScheme.primaryContainer
        item.isNext -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        item.isPending -> MaterialTheme.colorScheme.primary
        item.isNext -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
        else -> MaterialTheme.colorScheme.outline
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bgColor,
        border = BorderStroke(if (item.isPending) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            item.isDone -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            item.isPending -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = when {
                        item.isDone -> Icons.Rounded.CheckCircle
                        item.isPending -> Icons.Outlined.Lock
                        else -> Icons.Outlined.Schedule
                    },
                    contentDescription = null,
                    tint = when {
                        item.isDone -> MaterialTheme.colorScheme.primary
                        item.isPending -> MaterialTheme.colorScheme.onPrimary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(item.prayer.labelRes),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = when {
                        item.isDone && item.confirmedAtMillis != null ->
                            stringResource(
                                R.string.confirmed_at,
                                PrayerCalculator.formatClock(item.confirmedAtMillis, locale)
                            )
                        item.isPending -> stringResource(R.string.status_pending)
                        item.isNext -> stringResource(R.string.status_next_prayer)
                        else -> stringResource(R.string.status_upcoming)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (item.isPending || item.isDone) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (item.isPending) {
                FilledTonalButton(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("row_confirm_${item.prayer.key}"),
                ) {
                    Text(
                        text = PrayerCalculator.formatClock(item.timeMillis, locale),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            } else {
                Text(
                    text = PrayerCalculator.formatClock(item.timeMillis, locale),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (item.isDone) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun HistoryLogRow(
    log: PrayerLogEntity,
    locale: java.util.Locale,
) {
    val prayer = DailyPrayer.fromKey(log.prayerKey) ?: return
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(prayer.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = log.dateKey,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = PrayerCalculator.formatClock(log.confirmedAtMillis, locale),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
