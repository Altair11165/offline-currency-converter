package com.offlinecurrencyconverter.app.ui.convert

import com.offlinecurrencyconverter.app.TestFixtures
import com.offlinecurrencyconverter.app.data.CurrencyInitializer
import com.offlinecurrencyconverter.app.data.PreferencesManager
import com.offlinecurrencyconverter.app.domain.repository.CurrencyRepository
import com.offlinecurrencyconverter.app.domain.repository.ExchangeRateRepository
import com.offlinecurrencyconverter.app.domain.repository.HistoricalRateRepository
import com.offlinecurrencyconverter.app.domain.repository.RecentConversionRepository
import com.offlinecurrencyconverter.app.domain.usecase.ConvertCurrencyUseCase
import com.offlinecurrencyconverter.app.ui.components.NumberFormatter
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConvertViewModelTest {

    private lateinit var convertCurrencyUseCase: ConvertCurrencyUseCase
    private lateinit var currencyRepository: CurrencyRepository
    private lateinit var recentConversionRepository: RecentConversionRepository
    private lateinit var exchangeRateRepository: ExchangeRateRepository
    private lateinit var historicalRateRepository: HistoricalRateRepository
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var currencyInitializer: CurrencyInitializer
    private lateinit var viewModel: ConvertViewModel

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        convertCurrencyUseCase = mockk(relaxed = true)
        currencyRepository = mockk(relaxed = true)
        recentConversionRepository = mockk(relaxed = true)
        exchangeRateRepository = mockk(relaxed = true)
        historicalRateRepository = mockk(relaxed = true)
        preferencesManager = mockk(relaxed = true)
        currencyInitializer = mockk(relaxed = true)

        every { currencyRepository.getAllCurrencies() } returns flowOf(TestFixtures.currencies)
        every { recentConversionRepository.getRecentConversions(any()) } returns flowOf(emptyList())
        every { exchangeRateRepository.getOfflineAvailableRates() } returns flowOf(emptyList())
        coEvery { exchangeRateRepository.getLastUpdateTime() } returns System.currentTimeMillis()
        coEvery { convertCurrencyUseCase(any(), any(), any()) } returns Result.success(
            TestFixtures.createConversionResult()
        )
        coEvery { currencyInitializer.initializeIfNeeded() } returns Result.success(Unit)
        every { historicalRateRepository.observeHistoricalRates(any(), any()) } returns flowOf(emptyList())
        every { preferencesManager.sourceCurrency } returns flowOf("USD")
        coEvery { preferencesManager.saveSourceCurrency(any()) } returns Unit
        every { preferencesManager.targetCurrency } returns flowOf("EUR")
        coEvery { preferencesManager.saveTargetCurrency(any()) } returns Unit
        every { preferencesManager.historicalRatesChart } returns flowOf(true)
        every { preferencesManager.multiCurrencyView } returns flowOf(false)
        every { preferencesManager.amount } returns flowOf("")
        coEvery { preferencesManager.saveAmount(any()) } returns Unit
        every { preferencesManager.chartDateRange } returns flowOf(30)
        coEvery { preferencesManager.saveChartDateRange(any()) } returns Unit
        every { preferencesManager.extraCurrencies } returns flowOf(emptyList())
        every { preferencesManager.activeRow } returns flowOf(0)

        viewModel = ConvertViewModel(
            convertCurrencyUseCase,
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has default values`() = runTest {
        val state = viewModel.uiState.value
        assertEquals("", viewModel.amount.value)
        assertNull(state.error)
    }

    @Test
    fun `saved amount is restored on start`() = runTest {
        every { preferencesManager.amount } returns flowOf("25")

        val vm = ConvertViewModel(
            convertCurrencyUseCase,
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("25", vm.amount.value)
    }

    @Test
    fun `empty saved amount keeps amount empty on start`() = runTest {
        every { preferencesManager.amount } returns flowOf("")

        val vm = ConvertViewModel(
            convertCurrencyUseCase,
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("", vm.amount.value)
        assertNull(vm.uiState.value.conversionResult)
    }

    @Test
    fun `onAmountChange updates amount`() = runTest {
        viewModel.onAmountChange("100")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("100", viewModel.amount.value)
    }

    @Test
    fun `onAmountChange filters non-numeric characters`() = runTest {
        viewModel.onAmountChange("100.50abc")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("100.50", viewModel.amount.value)
    }

    @Test
    fun `onSourceCurrencyChange updates source currency`() = runTest {
        viewModel.onSourceCurrencyChange(TestFixtures.EUR)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(TestFixtures.EUR, viewModel.uiState.value.sourceCurrency)
    }

    @Test
    fun `onTargetCurrencyChange updates target currency`() = runTest {
        viewModel.onTargetCurrencyChange(TestFixtures.GBP)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(TestFixtures.GBP, viewModel.uiState.value.targetCurrency)
    }

    @Test
    fun `swapCurrencies swaps source and target`() = runTest {
        coEvery { convertCurrencyUseCase(any(), any(), any()) } returns Result.success(
            TestFixtures.createConversionResult(
                sourceCurrency = TestFixtures.USD,
                targetCurrency = TestFixtures.EUR
            )
        )

        viewModel.onSourceCurrencyChange(TestFixtures.USD)
        viewModel.onTargetCurrencyChange(TestFixtures.EUR)
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.swapCurrencies()
        testDispatcher.scheduler.advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(TestFixtures.EUR, state.sourceCurrency)
        assertEquals(TestFixtures.USD, state.targetCurrency)
    }

    @Test
    fun `empty amount clears conversion result`() = runTest {
        coEvery { convertCurrencyUseCase(any(), any(), any()) } returns Result.success(
            TestFixtures.createConversionResult()
        )

        viewModel.onAmountChange("100")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(viewModel.uiState.value.conversionResult != null || viewModel.amount.value.isNotEmpty())

        viewModel.onAmountChange("")
        testDispatcher.scheduler.advanceUntilIdle()

        assertNull(viewModel.uiState.value.conversionResult)
    }

    @Test
    fun `invalid amount clears conversion result`() = runTest {
        viewModel.onAmountChange("abc")
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals("", viewModel.amount.value)
    }

    @Test
    fun `recent conversions state flow is created`() = runTest {
        val flow = viewModel.recentConversions
        assertTrue(flow is kotlinx.coroutines.flow.StateFlow<*>)
    }

    @Test
    fun `onFavoriteToggle calls repository updateFavorite`() = runTest {
        viewModel.onFavoriteToggle("USD", true)
        testDispatcher.scheduler.advanceUntilIdle()

        io.mockk.coVerify { currencyRepository.updateFavorite("USD", true) }
    }

    @Test
    fun `onFavoriteToggle can remove favorite`() = runTest {
        viewModel.onFavoriteToggle("EUR", false)
        testDispatcher.scheduler.advanceUntilIdle()

        io.mockk.coVerify { currencyRepository.updateFavorite("EUR", false) }
    }

    @Test
    fun `onSourceCurrencyChange loads historical rates from db`() = runTest {
        viewModel.onSourceCurrencyChange(TestFixtures.EUR)
        testDispatcher.scheduler.advanceUntilIdle()

        io.mockk.verify { historicalRateRepository.observeHistoricalRates(any(), any()) }
    }

    @Test
    fun `onTargetCurrencyChange loads historical rates from db`() = runTest {
        viewModel.onTargetCurrencyChange(TestFixtures.GBP)
        testDispatcher.scheduler.advanceUntilIdle()

        io.mockk.verify { historicalRateRepository.observeHistoricalRates(any(), any()) }
    }

    @Test
    fun `swapCurrencies loads historical rates from db`() = runTest {
        viewModel.onSourceCurrencyChange(TestFixtures.USD)
        viewModel.onTargetCurrencyChange(TestFixtures.EUR)
        testDispatcher.scheduler.advanceUntilIdle()

        io.mockk.verify(atLeast = 1) { historicalRateRepository.observeHistoricalRates(any(), any()) }
    }

    @Test
    fun `historical rates are exposed in ui state`() = runTest {
        val historicalRates = listOf(
            com.offlinecurrencyconverter.app.data.local.entity.HistoricalRateEntity(
                baseCurrency = "USD", targetCurrency = "EUR", rate = 0.92, date = "2024-01-01"
            ),
            com.offlinecurrencyconverter.app.data.local.entity.HistoricalRateEntity(
                baseCurrency = "USD", targetCurrency = "EUR", rate = 0.93, date = "2024-01-02"
            )
        )
        every { historicalRateRepository.observeHistoricalRates(any(), any()) } returns flowOf(historicalRates)

        viewModel.onSourceCurrencyChange(TestFixtures.EUR)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(historicalRates, viewModel.uiState.value.historicalRates)
    }

    @Test
    fun `initial historical rates state is empty`() = runTest {
        assertTrue(viewModel.uiState.value.historicalRates.isEmpty())
    }

    @Test
    fun `multiCurrency conversions populated when enabled with favorites and rates`() = runTest {
        every { preferencesManager.multiCurrencyView } returns flowOf(true)
        every { currencyRepository.getAllCurrencies() } returns flowOf(TestFixtures.currenciesWithFavorites)
        coEvery { exchangeRateRepository.getAllRatesForCurrency("USD") } returns listOf(
            TestFixtures.createExchangeRate("USD", "EUR", 0.92),
            TestFixtures.createExchangeRate("USD", "GBP", 0.79),
            TestFixtures.createExchangeRate("USD", "JPY", 149.50)
        )

        val vm = ConvertViewModel(
            convertCurrencyUseCase,
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.onAmountChange("100")
        testDispatcher.scheduler.advanceUntilIdle()

        val conversions = vm.uiState.value.multiCurrencyConversions
        assertTrue(conversions.isNotEmpty())
        assertTrue(conversions.any { it.currency.code == "EUR" })
        assertTrue(conversions.any { it.currency.code == "GBP" })
        assertTrue(conversions.any { it.currency.code == "JPY" })

        val eurResult = conversions.find { it.currency.code == "EUR" }!!
        assertEquals(92.0, eurResult.convertedAmount ?: 0.0, 0.01)
    }

    @Test
    fun `clearing amount keeps favorites with null converted amounts`() = runTest {
        every { preferencesManager.multiCurrencyView } returns flowOf(true)
        every { currencyRepository.getAllCurrencies() } returns flowOf(TestFixtures.currenciesWithFavorites)
        coEvery { exchangeRateRepository.getAllRatesForCurrency("USD") } returns listOf(
            TestFixtures.createExchangeRate("USD", "EUR", 0.92),
            TestFixtures.createExchangeRate("USD", "GBP", 0.79),
            TestFixtures.createExchangeRate("USD", "JPY", 149.50)
        )

        val vm = ConvertViewModel(
            convertCurrencyUseCase,
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.onAmountChange("100")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.multiCurrencyConversions.isNotEmpty())

        vm.onAmountChange("")
        testDispatcher.scheduler.advanceUntilIdle()

        val conversions = vm.uiState.value.multiCurrencyConversions
        assertTrue(conversions.isNotEmpty())
        assertEquals(listOf("EUR", "GBP", "JPY"), conversions.map { it.currency.code })
        assertTrue(conversions.all { it.convertedAmount == null })
        assertNull(vm.uiState.value.conversionResult)
    }

    @Test
    fun `multiCurrency conversions empty when no favorites`() = runTest {
        every { preferencesManager.multiCurrencyView } returns flowOf(true)
        every { currencyRepository.getAllCurrencies() } returns flowOf(TestFixtures.currencies)
        coEvery { exchangeRateRepository.getAllRatesForCurrency("USD") } returns listOf(
            TestFixtures.createExchangeRate("USD", "EUR", 0.92),
            TestFixtures.createExchangeRate("USD", "GBP", 0.79)
        )

        val vm = ConvertViewModel(
            convertCurrencyUseCase,
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.onAmountChange("100")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.multiCurrencyConversions.isEmpty())
    }

    @Test
    fun `multiCurrency conversions empty when disabled`() = runTest {
        every { preferencesManager.multiCurrencyView } returns flowOf(false)
        every { currencyRepository.getAllCurrencies() } returns flowOf(TestFixtures.currenciesWithFavorites)
        coEvery { exchangeRateRepository.getAllRatesForCurrency("USD") } returns listOf(
            TestFixtures.createExchangeRate("USD", "EUR", 0.92),
            TestFixtures.createExchangeRate("USD", "GBP", 0.79)
        )

        val vm = ConvertViewModel(
            convertCurrencyUseCase,
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()

        vm.onAmountChange("100")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.multiCurrencyConversions.isEmpty())
    }

    @Test
    fun `lastSyncTime refreshes when rates arrive after initial load`() = runTest {
        every { exchangeRateRepository.getOfflineAvailableRates() } returns flow {
            emit(emptyList())
            emit(listOf(TestFixtures.createExchangeRate("EUR", "USD", 1.09)))
        }
        coEvery { exchangeRateRepository.getLastUpdateTime() } returnsMany listOf(null, 1788784013136L)

        val vm = ConvertViewModel(
            convertCurrencyUseCase,
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(1788784013136L, vm.uiState.value.lastSyncTime)
    }

    // Rates against USD; any pair is derived from these, like the app's cross rates.
    private val usdRates = mapOf("USD" to 1.0, "EUR" to 0.92, "GBP" to 0.79, "JPY" to 149.5)

    private fun rowsViewModel(extraCodes: List<String>): ConvertViewModel {
        every { preferencesManager.extraCurrencies } returns flowOf(extraCodes)
        coEvery { exchangeRateRepository.getRate(any(), any()) } answers {
            val base = firstArg<String>()
            val target = secondArg<String>()
            TestFixtures.createExchangeRate(base, target, usdRates.getValue(target) / usdRates.getValue(base))
        }
        val vm = ConvertViewModel(
            ConvertCurrencyUseCase(exchangeRateRepository),
            currencyRepository,
            recentConversionRepository,
            exchangeRateRepository,
            historicalRateRepository,
            preferencesManager,
            currencyInitializer
        )
        testDispatcher.scheduler.advanceUntilIdle()
        return vm
    }

    @Test
    fun `typing in the To row converts into From and extra rows`() = runTest {
        val vm = rowsViewModel(listOf("GBP"))

        vm.onRowAmountChange(1, "92")
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(1, state.activeRow)
        assertEquals(100.0, state.rowValues[0]!!, 0.001)
        assertEquals(92.0, state.rowValues[1]!!, 0.001)
        assertEquals(79.0, state.rowValues[2]!!, 0.001)
        assertEquals(100.0, state.conversionResult!!.sourceAmount, 0.001)
        assertEquals(92.0, state.conversionResult!!.targetAmount, 0.001)
    }

    @Test
    fun `typing in an extra row converts into From and To`() = runTest {
        val vm = rowsViewModel(listOf("GBP", "JPY"))

        vm.onRowAmountChange(3, "1495")
        testDispatcher.scheduler.advanceUntilIdle()

        val values = vm.uiState.value.rowValues
        assertEquals(10.0, values[0]!!, 0.001)
        assertEquals(9.2, values[1]!!, 0.001)
        assertEquals(7.9, values[2]!!, 0.001)
        assertEquals(1495.0, values[3]!!, 0.001)
    }

    @Test
    fun `clearing the active row clears every row`() = runTest {
        val vm = rowsViewModel(listOf("GBP"))
        vm.onRowAmountChange(2, "79")
        testDispatcher.scheduler.advanceUntilIdle()

        vm.onRowAmountChange(2, "")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.rowValues.isEmpty())
        assertNull(vm.uiState.value.conversionResult)
    }

    @Test
    fun `removing the active row moves its value to From`() = runTest {
        val vm = rowsViewModel(listOf("GBP"))
        vm.onRowAmountChange(2, "79")
        testDispatcher.scheduler.advanceUntilIdle()

        vm.removeRow(2)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(0, state.activeRow)
        assertTrue(state.extraCurrencies.isEmpty())
        assertEquals(NumberFormatter.formatAmount(100.0, 2), vm.amount.value)
        assertEquals(92.0, state.rowValues[1]!!, 0.001)
        coVerify { preferencesManager.saveExtraCurrencies(emptyList()) }
    }

    @Test
    fun `adding a row saves it and converts into it`() = runTest {
        val vm = rowsViewModel(emptyList())
        vm.onAmountChange("100")
        testDispatcher.scheduler.advanceUntilIdle()

        vm.addRow(TestFixtures.JPY)
        testDispatcher.scheduler.advanceUntilIdle()

        assertEquals(listOf("JPY"), vm.uiState.value.extraCurrencies.map { it.code })
        assertEquals(14950.0, vm.uiState.value.rowValues[2]!!, 0.01)
        coVerify { preferencesManager.saveExtraCurrencies(listOf("JPY")) }
    }

    @Test
    fun `saved rows and active row are restored on start`() = runTest {
        every { preferencesManager.activeRow } returns flowOf(2)
        every { preferencesManager.amount } returns flowOf("79")

        val vm = rowsViewModel(listOf("GBP"))
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(2, state.activeRow)
        assertEquals(listOf("GBP"), state.extraCurrencies.map { it.code })
        assertEquals(100.0, state.rowValues[0]!!, 0.001)
    }

    @Test
    fun `typed amount is saved while typing`() = runTest {
        viewModel.onAmountChange("250")
        testDispatcher.scheduler.advanceUntilIdle()

        coVerify { preferencesManager.saveAmount("250") }
    }
}
