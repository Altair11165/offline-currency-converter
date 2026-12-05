package com.offlinecurrencyconverter.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.offlinecurrencyconverter.app.R
import com.offlinecurrencyconverter.app.data.local.entity.HistoricalRateEntity
import com.offlinecurrencyconverter.app.domain.model.Currency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Every two rows make a pair, in row order: 3 rows give 3 pairs, 4 rows give 6. */
fun trendPairs(rowCount: Int): List<Pair<Int, Int>> =
    (0 until rowCount).flatMap { i -> (i + 1 until rowCount).map { j -> i to j } }

@Composable
fun TrendPager(
    rowCurrencies: List<Currency>,
    activeRow: Int,
    selectedDateRange: Int,
    onDateRangeChange: (Int) -> Unit,
    observeRates: (String, String) -> Flow<List<HistoricalRateEntity>>,
    modifier: Modifier = Modifier
) {
    val pairs = remember(rowCurrencies.size) { trendPairs(rowCurrencies.size) }
    if (pairs.isEmpty()) return
    // Open on the first pair that includes the row being typed in.
    val startPage = pairs.indexOfFirst { it.first == activeRow || it.second == activeRow }.coerceAtLeast(0)
    val pagerState = rememberPagerState(initialPage = startPage) { pairs.size }
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.trends),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.trend_page, pagerState.currentPage + 1, pairs.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            pairs.forEachIndexed { page, (a, b) ->
                FilterChip(
                    selected = pagerState.currentPage == page,
                    onClick = { scope.launch { pagerState.animateScrollToPage(page) } },
                    label = { Text("${rowCurrencies[a].code} · ${rowCurrencies[b].code}") },
                    modifier = Modifier.testTag("trend_chip_$page")
                )
            }
        }

        HorizontalPager(
            state = pagerState,
            // The next pair peeks in from the right, hinting that the card swipes.
            contentPadding = PaddingValues(end = 32.dp),
            pageSpacing = 12.dp,
            modifier = Modifier.testTag("rate_chart")
        ) { page ->
            val (a, b) = pairs[page]
            TrendPage(
                base = rowCurrencies[a],
                target = rowCurrencies[b],
                selectedDateRange = selectedDateRange,
                onDateRangeChange = onDateRangeChange,
                observeRates = observeRates
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            repeat(pairs.size) { page ->
                val selected = pagerState.currentPage == page
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(if (selected) 18.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                )
            }
        }
    }
}

@Composable
private fun TrendPage(
    base: Currency,
    target: Currency,
    selectedDateRange: Int,
    onDateRangeChange: (Int) -> Unit,
    observeRates: (String, String) -> Flow<List<HistoricalRateEntity>>
) {
    var flipped by rememberSaveable(base.code, target.code) { mutableStateOf(false) }
    val from = if (flipped) target else base
    val to = if (flipped) base else target
    val rates by remember(from.code, to.code) { observeRates(from.code, to.code) }
        .collectAsState(initial = emptyList())
    val points = rates.takeLast(selectedDateRange).map { it.date to it.rate }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SmallFlag(from)
                Text(
                    text = stringResource(R.string.rate_trend, from.code, to.code),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
                SmallFlag(to)
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = { flipped = !flipped }) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = stringResource(R.string.flip_pair)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 30, 90).forEach { days ->
                    FilterChip(
                        selected = selectedDateRange == days,
                        onClick = { onDateRangeChange(days) },
                        label = { Text(stringResource(R.string.chart_range_days, days)) }
                    )
                }
            }
            if (points.size >= 2) {
                RateChart(dataPoints = points)
                RateChartSummary(dataPoints = points)
            } else {
                Text(
                    text = stringResource(R.string.historical_rates_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SmallFlag(currency: Currency) {
    FlagDrawables.getFlagResource(currency.code)?.let { resId ->
        Image(
            painter = painterResource(id = resId),
            contentDescription = null,
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(2.dp))
        )
    }
}
