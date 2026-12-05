package com.offlinecurrencyconverter.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import com.offlinecurrencyconverter.app.domain.model.Currency
import com.offlinecurrencyconverter.app.ui.theme.OfflineCurrencyConverterTheme
import org.junit.Assert.assertEquals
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

    private fun setCard(gbpNoRate: Boolean = false) {
        composeTestRule.setContent {
            OfflineCurrencyConverterTheme {
                var active by remember { mutableIntStateOf(0) }
                ConversionCard(
                    rows = listOf(
                        CurrencyRow(usd, "100"),
                        CurrencyRow(eur, "92.00"),
                        CurrencyRow(gbp, "79.00", noRate = gbpNoRate)
                    ),
                    activeRow = active,
                    onRowAmountChange = { row, text -> edits += row to text; active = row },
                    onRowCurrencyClick = {},
                    rowRate = null,
                    error = null,
                    lastSyncTime = null,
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
    fun typingInACalculatedRowReplacesItsValue() {
        setCard()
        composeTestRule.onNodeWithTag("amount_input_1").performClick()
        composeTestRule.onNodeWithTag("amount_input_1").performTextInput("5")
        composeTestRule.runOnIdle {
            assertEquals(1 to "5", edits.last())
        }
    }

    @Test
    fun longPressOnAnExtraRowCurrencyRemovesIt() {
        setCard()
        composeTestRule.onNodeWithTag("row_currency_2").performTouchInput { longClick() }
        composeTestRule.onNodeWithTag("add_row_button").performClick()
        composeTestRule.runOnIdle {
            assertEquals(listOf(2), removed)
            assertEquals(1, addClicks)
        }
    }

    @Test
    fun rowWithoutRateSaysSo() {
        setCard(gbpNoRate = true)
        composeTestRule.onNodeWithTag("no_rate_2").assertIsDisplayed()
    }
}
