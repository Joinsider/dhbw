/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.ui.pages

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.fampopprol.dhbwhorb.core.error.AppError
import de.fampopprol.dhbwhorb.data.helpers.TimeHelper
import de.fampopprol.dhbwhorb.domain.mensa.MensaConstants
import de.fampopprol.dhbwhorb.domain.mensa.MensaDay
import de.fampopprol.dhbwhorb.domain.mensa.MensaDayPlan
import de.fampopprol.dhbwhorb.presentation.mensa.MensaIntent
import de.fampopprol.dhbwhorb.presentation.mensa.MensaState
import de.fampopprol.dhbwhorb.presentation.mensa.MensaStore
import de.fampopprol.dhbwhorb.resources.Res
import de.fampopprol.dhbwhorb.resources.mensa_attribution
import de.fampopprol.dhbwhorb.resources.mensa_canteen_subtitle
import de.fampopprol.dhbwhorb.resources.mensa_closed_description
import de.fampopprol.dhbwhorb.resources.mensa_closed_title
import de.fampopprol.dhbwhorb.resources.mensa_next_day
import de.fampopprol.dhbwhorb.resources.mensa_no_meals
import de.fampopprol.dhbwhorb.resources.mensa_open_in_browser
import de.fampopprol.dhbwhorb.resources.mensa_previous_day
import de.fampopprol.dhbwhorb.resources.mensa_stale_warning
import de.fampopprol.dhbwhorb.resources.mensa_title
import de.fampopprol.dhbwhorb.resources.mensa_today
import de.fampopprol.dhbwhorb.resources.retry
import de.fampopprol.dhbwhorb.ui.mensa.MensaCardBanner
import de.fampopprol.dhbwhorb.ui.mensa.MensaDayChipsContainer
import de.fampopprol.dhbwhorb.ui.mensa.MensaMealCard
import de.fampopprol.dhbwhorb.ui.mensa.NfcAvailability
import de.fampopprol.dhbwhorb.ui.mensa.rememberMensaCardScanEffect
import de.fampopprol.dhbwhorb.ui.mensa.rememberNfcAvailability
import de.fampopprol.dhbwhorb.ui.mensa.rememberNfcSettingsOpener
import de.fampopprol.dhbwhorb.ui.mensa.toMensaUserMessage
import de.fampopprol.dhbwhorb.ui.navigation.BottomNavItem
import de.fampopprol.dhbwhorb.ui.navigation.BottomNavigationBar
import de.fampopprol.dhbwhorb.ui.schedule.modules.week.getDayName
import de.fampopprol.dhbwhorb.ui.store.collectState
import de.fampopprol.dhbwhorb.util.isMobilePlatform
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MensaPage(
    onNavigate: (BottomNavItem) -> Unit = {},
    modifier: Modifier = Modifier,
    store: MensaStore = koinInject()
) {
    val uiState by store.collectState()
    val nfcAvailability = rememberNfcAvailability()
    val openNfcSettings = rememberNfcSettingsOpener()

    rememberMensaCardScanEffect(
        isScanning = uiState.isScanningCard,
        onResult = { balance -> store.dispatch(MensaIntent.CardScanned(balance)) },
        onError = { error -> store.dispatch(MensaIntent.CardScanFailed(error)) }
    )

    LaunchedEffect(Unit) {
        store.dispatch(MensaIntent.EnsureLoaded)
    }

    Scaffold(
        modifier = if (isMobilePlatform()) {
            modifier.statusBarsPadding()
        } else {
            modifier
        },
        bottomBar = {
            BottomNavigationBar(
                currentItem = BottomNavItem.MENSA,
                onItemSelected = onNavigate
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            MensaContent(
                uiState = uiState,
                nfcAvailability = nfcAvailability,
                openNfcSettings = openNfcSettings,
                onIntent = store::dispatch
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MensaContent(
    uiState: MensaState,
    nfcAvailability: NfcAvailability,
    openNfcSettings: (() -> Unit)?,
    onIntent: (MensaIntent) -> Unit,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val isRefreshing = uiState.isLoadingDays || (uiState.isLoadingPlan && uiState.currentPlan != null)

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { onIntent(MensaIntent.Refresh) },
        modifier = modifier.fillMaxSize().testTag("mensaPage")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.mensa_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(Res.string.mensa_canteen_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (nfcAvailability != NfcAvailability.UNAVAILABLE) {
                item(key = "cardBanner") {
                    MensaCardBanner(
                        nfcAvailability = nfcAvailability,
                        cardBalance = uiState.cardBalance,
                        isScanning = uiState.isScanningCard,
                        cardError = uiState.cardError,
                        onStartScan = { onIntent(MensaIntent.CardScanStarted) },
                        onCancelScan = { onIntent(MensaIntent.CardScanCancelled) },
                        onClearBalance = { onIntent(MensaIntent.ClearCardBalance) },
                        onOpenNfcSettings = openNfcSettings
                    )
                }
            }

            item(key = "daySelector") {
                MensaDaySelector(
                    selectedDate = uiState.selectedDate,
                    availableDays = uiState.availableDays,
                    dayPlans = uiState.dayPlans,
                    onSelectDate = { onIntent(MensaIntent.SelectDate(it)) },
                    onPreviousDay = { onIntent(MensaIntent.PreviousDay) },
                    onNextDay = { onIntent(MensaIntent.NextDay) },
                    onToday = { onIntent(MensaIntent.SelectToday) }
                )
            }

            val refreshError = uiState.refreshError
            if (refreshError != null && uiState.currentPlan != null) {
                item(key = "staleBanner") {
                    StalePlanBanner(error = refreshError)
                }
            }

            val plan = uiState.currentPlan
            val blockingError = uiState.error

            when {
                (uiState.isLoadingDays || uiState.isLoadingPlan) && plan == null -> {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 48.dp)
                                .testTag("mensaLoading"),
                            contentAlignment = Alignment.Center
                        ) {
                            LoadingIndicator(modifier = Modifier.size(44.dp))
                        }
                    }
                }

                blockingError != null && plan == null -> {
                    item(key = "blockingError") {
                        MensaErrorCard(
                            error = blockingError,
                            onRetry = { onIntent(MensaIntent.Refresh) },
                            onOpenBrowser = {
                                uriHandler.openUri(MensaConstants.STUDIERENDENWERK_SPEISEPLAN_URL)
                            }
                        )
                    }
                }

                plan?.isClosed == true -> {
                    item(key = "closed") {
                        MensaEmptyCard(
                            title = stringResource(Res.string.mensa_closed_title),
                            description = stringResource(Res.string.mensa_closed_description),
                            modifier = Modifier.testTag("mensaClosedCard")
                        )
                    }
                }

                plan != null && plan.meals.isEmpty() -> {
                    item(key = "empty") {
                        MensaEmptyCard(
                            title = stringResource(Res.string.mensa_no_meals),
                            description = null,
                            modifier = Modifier.testTag("mensaEmptyCard")
                        )
                    }
                }

                else -> {
                    uiState.groupedMeals.forEach { group ->
                        item(key = "cat_${group.category}") {
                            Text(
                                text = group.category,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        items(
                            items = group.meals,
                            key = { meal -> "meal_${meal.id}_${meal.name}" }
                        ) { meal ->
                            MensaMealCard(meal = meal)
                        }
                    }
                }
            }

            item(key = "attribution") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(
                        onClick = { uriHandler.openUri(MensaConstants.OPENMENSA_URL) }
                    ) {
                        Text(
                            text = stringResource(Res.string.mensa_attribution),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MensaDaySelector(
    selectedDate: LocalDate,
    availableDays: List<MensaDay>,
    dayPlans: Map<LocalDate, MensaDayPlan> = emptyMap(),
    onSelectDate: (LocalDate) -> Unit,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPreviousDay) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = stringResource(Res.string.mensa_previous_day)
                )
            }

            Column(
                modifier = Modifier
                    .clip(MaterialTheme.shapes.small)
                    .clickable(onClick = onToday)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${getDayName(selectedDate.dayOfWeek, short = false)}, ${formatShortDate(selectedDate)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (selectedDate != TimeHelper.now().date) {
                    Text(
                        text = stringResource(Res.string.mensa_today),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            IconButton(onClick = onNextDay) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = stringResource(Res.string.mensa_next_day)
                )
            }
        }

        if (availableDays.isNotEmpty()) {
            val listState = rememberLazyListState()
            MensaDayChipsContainer(
                listState = listState,
                modifier = Modifier.fillMaxWidth()
            ) {
                LazyRow(
                    state = listState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = availableDays,
                        key = { day -> day.date.toString() }
                    ) { day ->
                        val dayShort = getDayName(day.date.dayOfWeek, short = true)
                        val dateLabel = formatShortDate(day.date)
                        val cachedPlan = dayPlans[day.date]
                        val isUnavailable = day.isClosed ||
                            cachedPlan?.isClosed == true ||
                            cachedPlan?.meals?.isEmpty() == true
                        FilterChip(
                            selected = day.date == selectedDate,
                            onClick = { onSelectDate(day.date) },
                            label = {
                                Text(
                                    text = "$dayShort $dateLabel",
                                    color = if (isUnavailable && day.date != selectedDate) {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StalePlanBanner(error: AppError) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth().testTag("mensaStaleBanner")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                text = stringResource(Res.string.mensa_stale_warning, error.toMensaUserMessage()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun MensaErrorCard(
    error: AppError,
    onRetry: () -> Unit,
    onOpenBrowser: () -> Unit
) {
    ElevatedCard(
        modifier = Modifier.fillMaxWidth().testTag("mensaErrorCard"),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = error.toMensaUserMessage(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onRetry) {
                    Text(text = stringResource(Res.string.retry))
                }
                OutlinedButton(onClick = onOpenBrowser) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(Res.string.mensa_open_in_browser))
                }
            }
        }
    }
}

@Composable
private fun MensaEmptyCard(
    title: String,
    description: String?,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Restaurant,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

private fun formatShortDate(date: LocalDate): String {
    val day = date.day.toString().padStart(2, '0')
    val month = date.month.number.toString().padStart(2, '0')
    return "$day.$month."
}
