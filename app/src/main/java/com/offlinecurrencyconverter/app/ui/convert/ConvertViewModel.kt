package com.offlinecurrencyconverter.app.ui.convert

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.offlinecurrencyconverter.app.data.CurrencyInitializer
import com.offlinecurrencyconverter.app.data.PreferencesManager
import com.offlinecurrencyconverter.app.data.local.entity.HistoricalRateEntity
import com.offlinecurrencyconverter.app.domain.model.ConversionResult
import com.offlinecurrencyconverter.app.domain.model.Currency
import com.offlinecurrencyconverter.app.domain.model.ExchangeRate
import com.offlinecurrencyconverter.app.domain.repository.CurrencyRepository
import com.offlinecurrencyconverter.app.domain.repository.ExchangeRateRepository
import com.offlinecurrencyconverter.app.domain.repository.HistoricalRateRepository
import com.offlinecurrencyconverter.app.domain.repository.RecentConversionRepository
import com.offlinecurrencyconverter.app.domain.usecase.ConvertCurrencyUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.offlinecurrencyconverter.app.ui.components.NumberFormatter
import java.util.Locale

data class MultiCurrencyResult(
    val currency: Currency,
    val rate: Double,
    val convertedAmount: Double?
)

// Rate shown under the rows: 1 [from] = [rate] [to], from the row being edited.
data class RowRate(
    val from: Currency,
    val to: Currency,
    val rate: Double
)

data class ConvertUiState(
    val sourceCurrency: Currency? = null,
    val targetCurrency: Currency? = null,
    val conversionResult: ConversionResult? = null,
    val error: String? = null,
    val isCurrenciesLoading: Boolean = true,
    val currenciesError: String? = null,
    val isRefreshing: Boolean = false,
    val lastSyncTime: Long? = null,
    val recentCurrencies: List<Currency> = emptyList(),
    val historicalRates: List<HistoricalRateEntity> = emptyList(),
    val filteredHistoricalRates: List<HistoricalRateEntity> = emptyList(),
    val selectedDateRange: Int = 30,
    val multiCurrencyConversions: List<MultiCurrencyResult> = emptyList(),
    val multiCurrencyView: Boolean = false,
    val historicalRatesChart: Boolean = true,
    // Rows are [sourceCurrency, targetCurrency] + extraCurrencies.
    val extraCurrencies: List<Currency> = emptyList(),
    // The row the user typed in last; every other row is converted from it.
    val activeRow: Int = 0,
    // Converted amount for each row, in row order; empty when there is no amount.
    val rowValues: List<Double?> = emptyList(),
    val rowRate: RowRate? = null
)

@OptIn(FlowPreview::class)
@HiltViewModel
class ConvertViewModel @Inject constructor(
    private val convertCurrencyUseCase: ConvertCurrencyUseCase,
    private val currencyRepository: CurrencyRepository,
    private val recentConversionRepository: RecentConversionRepository,
    private val exchangeRateRepository: ExchangeRateRepository,
    private val historicalRateRepository: HistoricalRateRepository,
    private val preferencesManager: PreferencesManager,
    private val currencyInitializer: CurrencyInitializer
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConvertUiState())
    val uiState: StateFlow<ConvertUiState> = _uiState.asStateFlow()

    private val _amount = MutableStateFlow("")
    val amount: StateFlow<String> = _amount.asStateFlow()

    val currencies: StateFlow<List<Currency>> = currencyRepository.getAllCurrencies()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentConversions: StateFlow<List<ConversionResult>> = recentConversionRepository.getRecentConversions()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _recentCurrencies = MutableStateFlow<List<Currency>>(emptyList())
    val recentCurrencies: StateFlow<List<Currency>> = _recentCurrencies.asStateFlow()

    private var historicalRatesJob: Job? = null

    init {
        loadSavedCurrencies()
        loadLastSyncTime()
        observeRatesForLastSyncTime()
        loadRecentCurrencies()
        retryLoadingCurrencies()
        loadInitialHistoricalRates()
        loadMultiCurrencyViewPreference()
        loadHistoricalRatesChartPreference()
        loadSavedAmount()
        loadSavedChartDateRange()
        observeAmountForConversion()
    }

    private fun observeAmountForConversion() {
        viewModelScope.launch {
            _amount.debounce(300).collect { recompute() }
        }
    }

    private fun loadSavedCurrencies() {
        viewModelScope.launch {
            currencies.collect { list ->
                if (list.isNotEmpty()) {
                    val savedSource = preferencesManager.sourceCurrency.first()
                    val savedTarget = preferencesManager.targetCurrency.first()

                    val sourceCurrency = list.find { it.code == savedSource }
                        ?: list.find { it.code == "USD" }
                        ?: list.first()

                    val targetCurrency = list.find { it.code == savedTarget }
                        ?: list.find { it.code == "EUR" }
                        ?: list.getOrNull(1)
                        ?: list.first()

                    val extraCurrencies = preferencesManager.extraCurrencies.first()
                        .mapNotNull { code -> list.find { it.code == code } }
                    val activeRow = preferencesManager.activeRow.first()
                        .takeIf { it in 0 until 2 + extraCurrencies.size } ?: 0

                    _uiState.value = _uiState.value.copy(
                        sourceCurrency = sourceCurrency,
                        targetCurrency = targetCurrency,
                        extraCurrencies = extraCurrencies,
                        activeRow = activeRow
                    )

                    recompute()
                }
            }
        }
    }

    private fun loadInitialHistoricalRates() {
        viewModelScope.launch {
            uiState.first { it.sourceCurrency != null && it.targetCurrency != null }
            loadHistoricalRates()
        }
    }

    fun retryLoadingCurrencies() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isCurrenciesLoading = true,
                currenciesError = null
            )
            val result = currencyInitializer.initializeIfNeeded()
            result.fold(
                onSuccess = {
                    _uiState.value = _uiState.value.copy(isCurrenciesLoading = false)
                },
                onFailure = { _ ->
                    _uiState.value = _uiState.value.copy(
                        isCurrenciesLoading = false,
                        currenciesError = "Internet connection is required on first launch to download currency data"
                    )
                }
            )
        }
    }

    private fun loadLastSyncTime() {
        viewModelScope.launch {
            val lastSync = exchangeRateRepository.getLastUpdateTime()
            _uiState.value = _uiState.value.copy(lastSyncTime = lastSync)
        }
    }

    private fun observeRatesForLastSyncTime() {
        viewModelScope.launch {
            exchangeRateRepository.getOfflineAvailableRates().collect { rates ->
                if (rates.isNotEmpty()) {
                    val lastSync = exchangeRateRepository.getLastUpdateTime()
                    _uiState.value = _uiState.value.copy(lastSyncTime = lastSync)
                }
            }
        }
    }

    private fun loadSavedAmount() {
        viewModelScope.launch {
            val saved = preferencesManager.amount.first()
            if (saved.isNotEmpty()) {
                _amount.value = NumberFormatter.formatInput(saved, Locale.getDefault())
            }
        }
    }

    private fun loadSavedChartDateRange() {
        viewModelScope.launch {
            val saved = preferencesManager.chartDateRange.first()
            _uiState.value = _uiState.value.copy(selectedDateRange = saved)
        }
    }

    private fun loadMultiCurrencyViewPreference() {
        viewModelScope.launch {
            preferencesManager.multiCurrencyView.collect { enabled ->
                _uiState.value = _uiState.value.copy(multiCurrencyView = enabled)
                if (!enabled) {
                    _uiState.value = _uiState.value.copy(multiCurrencyConversions = emptyList())
                } else {
                    recompute()
                }
            }
        }
        viewModelScope.launch {
            currencies.collect {
                if (_uiState.value.multiCurrencyView) {
                    recompute()
                }
            }
        }
    }

    private fun loadHistoricalRatesChartPreference() {
        viewModelScope.launch {
            preferencesManager.historicalRatesChart.collect { enabled ->
                _uiState.value = _uiState.value.copy(historicalRatesChart = enabled)
                if (enabled) {
                    loadHistoricalRates()
                } else {
                    historicalRatesJob?.cancel()
                    _uiState.value = _uiState.value.copy(historicalRates = emptyList())
                }
            }
        }
    }

    private fun loadRecentCurrencies() {
        viewModelScope.launch {
            preferencesManager.recentCurrencies.collect { recentCodes ->
                val allCurrencies = currencies.value
                val recent = recentCodes.mapNotNull { code ->
                    allCurrencies.find { it.code == code }
                }
                _recentCurrencies.value = recent
                _uiState.value = _uiState.value.copy(recentCurrencies = recent)
            }
        }
    }

    fun refreshLastSyncTime() {
        loadLastSyncTime()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isRefreshing = true)
            val result = exchangeRateRepository.fetchLatestRates(
                baseCurrency = "EUR",
                targetCurrencies = emptyList()
            )
            if (result.isSuccess) {
                exchangeRateRepository.fetchAndStoreHistoricalRates().onFailure {
                    Log.w(TAG, "Historical sync failed after refresh: ${it.message}")
                }
            }
            result.fold(
                onSuccess = {
                    val lastSync = exchangeRateRepository.getLastUpdateTime()
                    _uiState.value = _uiState.value.copy(
                        isRefreshing = false,
                        lastSyncTime = lastSync
                    )
                },
                onFailure = {
                    _uiState.value = _uiState.value.copy(isRefreshing = false)
                }
            )
        }
    }

    fun onAmountChange(newAmount: String) = onRowAmountChange(0, newAmount)

    fun onRowAmountChange(row: Int, newAmount: String) {
        val rowChanged = row != _uiState.value.activeRow
        if (rowChanged) {
            _uiState.value = _uiState.value.copy(activeRow = row)
            viewModelScope.launch { preferencesManager.saveActiveRow(row) }
        }
        val locale = Locale.getDefault()
        val formatted = NumberFormatter.formatEditedInput(newAmount, locale)
        _amount.value = formatted
        saveAmount()
        val parsed = NumberFormatter.parseInput(formatted, locale)
        // Empty input clears at once; a new row recomputes at once even if the text is unchanged.
        if (formatted.isEmpty() || parsed == null || rowChanged) {
            recompute()
        }
    }

    fun onRowCurrencyChange(row: Int, currency: Currency) {
        when (row) {
            0 -> onSourceCurrencyChange(currency)
            1 -> onTargetCurrencyChange(currency)
            else -> {
                val extras = _uiState.value.extraCurrencies.toMutableList()
                if (row - 2 !in extras.indices) return
                extras[row - 2] = currency
                updateExtraCurrencies(extras, _uiState.value.activeRow, currency)
            }
        }
    }

    fun addRow(currency: Currency) {
        updateExtraCurrencies(_uiState.value.extraCurrencies + currency, _uiState.value.activeRow, currency)
    }

    fun removeRow(row: Int) {
        val state = _uiState.value
        if (row - 2 !in state.extraCurrencies.indices) return
        val activeRow = when {
            state.activeRow == row -> {
                // Keep the shown amounts: the From row now holds what this row was converting from.
                _amount.value = state.rowValues.getOrNull(0)?.let { NumberFormatter.formatAmount(it, 2) } ?: ""
                saveAmount()
                0
            }
            state.activeRow > row -> state.activeRow - 1
            else -> state.activeRow
        }
        updateExtraCurrencies(state.extraCurrencies.filterIndexed { i, _ -> i != row - 2 }, activeRow, null)
    }

    // Saved on each user edit, not from the amount flow, so startup can't overwrite the saved value
    // before it loads. onCleared() can't save: viewModelScope is already cancelled there.
    private fun saveAmount() {
        val amount = _amount.value
        viewModelScope.launch { preferencesManager.saveAmount(amount) }
    }

    private fun updateExtraCurrencies(extras: List<Currency>, activeRow: Int, picked: Currency?) {
        _uiState.value = _uiState.value.copy(extraCurrencies = extras, activeRow = activeRow, error = null)
        viewModelScope.launch {
            preferencesManager.saveExtraCurrencies(extras.map { it.code })
            preferencesManager.saveActiveRow(activeRow)
            picked?.let { preferencesManager.addRecentCurrency(it.code) }
        }
        recompute()
    }

    fun onSourceCurrencyChange(currency: Currency) {
        _uiState.value = _uiState.value.copy(sourceCurrency = currency, error = null)
        viewModelScope.launch {
            preferencesManager.saveSourceCurrency(currency.code)
            preferencesManager.addRecentCurrency(currency.code)
        }
        recompute()
        loadHistoricalRates()
    }

    fun onTargetCurrencyChange(currency: Currency) {
        _uiState.value = _uiState.value.copy(targetCurrency = currency, error = null)
        viewModelScope.launch {
            preferencesManager.saveTargetCurrency(currency.code)
            preferencesManager.addRecentCurrency(currency.code)
        }
        recompute()
        loadHistoricalRates()
    }

    fun onFavoriteToggle(currencyCode: String, isFavorite: Boolean) {
        viewModelScope.launch {
            currencyRepository.updateFavorite(currencyCode, isFavorite)
        }
    }

    /** History for one trend page; pairs without EUR are derived by the repository. */
    fun observeTrend(base: String, target: String) =
        historicalRateRepository.observeHistoricalRates(base, target)

    private fun loadHistoricalRates() {
        if (!_uiState.value.historicalRatesChart) return
        val source = _uiState.value.sourceCurrency ?: return
        val target = _uiState.value.targetCurrency ?: return

        historicalRatesJob?.cancel()
        historicalRatesJob = viewModelScope.launch {
            historicalRateRepository.observeHistoricalRates(source.code, target.code)
                .collect { rates ->
                    _uiState.value = _uiState.value.copy(historicalRates = rates)
                    applyDateRangeFilter()
                }
        }
    }

    fun onDateRangeChange(days: Int) {
        _uiState.value = _uiState.value.copy(selectedDateRange = days)
        applyDateRangeFilter()
        viewModelScope.launch {
            preferencesManager.saveChartDateRange(days)
        }
    }

    private fun applyDateRangeFilter() {
        val allRates = _uiState.value.historicalRates
        val days = _uiState.value.selectedDateRange
        val filtered = if (allRates.size <= days) {
            allRates
        } else {
            allRates.takeLast(days)
        }
        _uiState.value = _uiState.value.copy(filteredHistoricalRates = filtered)
    }

    /**
     * Converts the typed amount from the active row into every other row, the From -> To
     * result (chart, copy, recents) and the favorites list.
     */
    private fun recompute() {
        val state = _uiState.value
        val source = state.sourceCurrency ?: return
        val target = state.targetCurrency ?: return
        val rows = listOf(source, target) + state.extraCurrencies
        val active = rows.getOrElse(state.activeRow) { source }
        val amount = NumberFormatter.parseInput(_amount.value, Locale.getDefault())
        viewModelScope.launch {
            if (amount == null) {
                _uiState.value = _uiState.value.copy(conversionResult = null, rowValues = emptyList(), rowRate = null)
            } else {
                val rowValues = rows.map { convertCurrencyUseCase(amount, active, it).getOrNull()?.targetAmount }
                val rateTo = rows.filterIndexed { i, _ -> i != state.activeRow }.firstOrNull()
                val rowRate = rateTo?.let { to ->
                    convertCurrencyUseCase(1.0, active, to).getOrNull()?.let { RowRate(active, to, it.targetAmount) }
                }
                val result = convertCurrencyUseCase(amount, active, source).mapCatching {
                    convertCurrencyUseCase(it.targetAmount, source, target).getOrThrow()
                }
                result.fold(
                    onSuccess = { conversion ->
                        _uiState.value = _uiState.value.copy(
                            conversionResult = conversion,
                            error = null,
                            rowValues = rowValues,
                            rowRate = rowRate
                        )
                    },
                    onFailure = { error ->
                        _uiState.value = _uiState.value.copy(
                            conversionResult = null,
                            error = error.message,
                            rowValues = rowValues,
                            rowRate = rowRate
                        )
                    }
                )
            }
            if (_uiState.value.multiCurrencyView) {
                performMultiCurrencyConversion(amount, active, rows.map { it.code }.toSet())
            }
        }
    }

    // Favorites leave out currencies already shown as rows.
    private fun performMultiCurrencyConversion(amount: Double?, source: Currency, rowCodes: Set<String>) {
        viewModelScope.launch {
            val allRates = exchangeRateRepository.getAllRatesForCurrency(source.code)
            if (allRates.isEmpty()) {
                _uiState.value = _uiState.value.copy(multiCurrencyConversions = emptyList())
                return@launch
            }

            val favorites = currencies.value.filter { it.isFavorite && it.code !in rowCodes }

            if (favorites.isEmpty()) {
                _uiState.value = _uiState.value.copy(multiCurrencyConversions = emptyList())
                return@launch
            }

            val conversions = favorites.mapNotNull { currency ->
                val rate = allRates.find { it.targetCurrency == currency.code }?.rate
                    ?: return@mapNotNull null
                MultiCurrencyResult(
                    currency = currency,
                    rate = rate,
                    convertedAmount = amount?.times(rate)
                )
            }

            _uiState.value = _uiState.value.copy(multiCurrencyConversions = conversions)
        }
    }

    fun saveConversion() {
        val result = _uiState.value.conversionResult ?: return
        viewModelScope.launch {
            recentConversionRepository.saveConversion(result)
        }
    }

    companion object {
        private const val TAG = "ConvertViewModel"
    }
}
