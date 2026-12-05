package com.offlinecurrencyconverter.app.ui.components

import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.offlinecurrencyconverter.app.domain.model.Currency
import com.offlinecurrencyconverter.app.ui.theme.OfflineCurrencyConverterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ConversionCardRowsUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val usd = Currency(code = "USD", name = "US Dollar", symbol = "$")
    private val eur = Currency(code = "EUR", name = "Euro", symbol = "€")
    private val gbp = Currency(code = "GBP", name = "British Pound", symbol = "£")

    private val edits = mutableListOf<Pair<Int, String>>()
    private val removed = mutableListOf<Int>()
    private var addClicks = 0

    private fun setCard() {
        composeTestRule.setContent {
            OfflineCurrencyConverterTheme {
                ConversionCard(
                    amount = "100",
                    onAmountChange = { edits += 0 to it },
                    sourceCurrency = usd,
                    targetCurrency = eur,
                    onSourceCurrencyClick = {},
                    onTargetCurrencyClick = {},
                    onSwap = {},
                    conversionResult = null,
                    error = null,
                    lastSyncTime = null,
                    otherRowTexts = listOf("92.00", "79.00"),
                    extraCurrencies = listOf(gbp),
                    onRowAmountChange = { row, text -> edits += row to text },
                    onRemoveRow = { removed += it },
                    onAddRow = { addClicks++ }
                )
            }
        }
    }

    @Test
    fun everyRowShowsItsAmount() {
        setCard()
        composeTestRule.onNodeWithTag("amount_input").assertTextContains("100")
        composeTestRule.onNodeWithTag("amount_input_1").assertTextContains("92.00")
        composeTestRule.onNodeWithTag("amount_input_2").assertTextContains("79.00")
    }

    @Test
    fun typingInARowReportsThatRow() {
        setCard()
        composeTestRule.onNodeWithTag("amount_input_2").performTextInput("5")
        composeTestRule.runOnIdle {
            assertTrue(edits.isNotEmpty())
            assertEquals(2, edits.last().first)
        }
    }

    @Test
    fun removeAndAddButtonsReportClicks() {
        setCard()
        composeTestRule.onNodeWithTag("remove_row_2").performClick()
        composeTestRule.onNodeWithTag("add_row_button").performClick()
        composeTestRule.runOnIdle {
            assertEquals(listOf(2), removed)
            assertEquals(1, addClicks)
        }
    }
}
