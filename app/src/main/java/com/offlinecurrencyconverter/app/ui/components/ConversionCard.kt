package com.offlinecurrencyconverter.app.ui.components

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.offlinecurrencyconverter.app.R
import com.offlinecurrencyconverter.app.domain.model.ConversionResult
import com.offlinecurrencyconverter.app.domain.model.Currency
import com.offlinecurrencyconverter.app.ui.convert.MultiCurrencyResult
import com.offlinecurrencyconverter.app.ui.convert.RowRate
import java.util.Locale

private val ResultAreaHeight = 56.dp
private val RowShape = RoundedCornerShape(16.dp)

/** One currency row: its currency and the text shown in its amount field. */
data class CurrencyRow(
    val currency: Currency?,
    val text: String,
    // An amount is entered but this currency has no rate to convert into.
    val noRate: Boolean = false
)

@Composable
fun ConversionCard(
    rows: List<CurrencyRow>,
    activeRow: Int,
    onRowAmountChange: (Int, String) -> Unit,
    onRowCurrencyClick: (Int) -> Unit,
    rowRate: RowRate?,
    error: String?,
    lastSyncTime: Long?,
    multiCurrencyConversions: List<MultiCurrencyResult> = emptyList(),
    modifier: Modifier = Modifier,
    detectionInfo: String? = null,
    onRemoveRow: (Int) -> Unit = {},
    onAddRow: (() -> Unit)? = null
) {
    val focusRequesters = remember(rows.size) { List(rows.size) { FocusRequester() } }
    val keyboardController = LocalSoftwareKeyboardController.current
    val rowsReady = rows.firstOrNull()?.currency != null

    // Open the keyboard on the row the user last typed in.
    LaunchedEffect(rowsReady) {
        if (rowsReady) {
            focusRequesters.getOrNull(activeRow)?.requestFocus()
            keyboardController?.show()
        }
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        // #8: a darker card than the default, so text stands out in dark mode.
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (detectionInfo != null) {
                Text(
                    text = detectionInfo,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .testTag("last_sync_info")
            ) {
                val syncColor = when {
                    lastSyncTime == null -> Color(0xFFD32F2F)
                    System.currentTimeMillis() - lastSyncTime < 24 * 60 * 60 * 1000 -> Color(0xFF2E7D32)
                    System.currentTimeMillis() - lastSyncTime < 48 * 60 * 60 * 1000 -> Color(0xFFF9A825)
                    else -> Color(0xFFD32F2F)
                }
                Canvas(modifier = Modifier.size(8.dp)) {
                    drawCircle(color = syncColor)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = formatLastSyncTimeComposable(lastSyncTime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            rows.forEachIndexed { index, row ->
                key(index, row.currency?.code) {
                    CurrencyAmountRow(
                        row = row,
                        index = index,
                        active = index == activeRow,
                        onTextChange = { onRowAmountChange(index, it) },
                        onCurrencyClick = { onRowCurrencyClick(index) },
                        // From and To always stay; extra rows can be removed.
                        onRemove = if (index >= 2) ({ onRemoveRow(index) }) else null,
                        focusRequester = focusRequesters[index]
                    )
                }
            }

            if (onAddRow != null) {
                TextButton(
                    onClick = onAddRow,
                    modifier = Modifier
                        .align(Alignment.Start)
                        .testTag("add_row_button")
                ) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.add_currency))
                }
            }

            ConversionResultArea(error = error, rowRate = rowRate, rows = rows)

            if (multiCurrencyConversions.isNotEmpty()) {
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.quick_convert),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("multi_currency_section")
                )
                Spacer(modifier = Modifier.height(8.dp))
                multiCurrencyConversions.forEach { result ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp)
                        ) {
                            FlagDrawables.getFlagResource(result.currency.code)?.let { resId ->
                                Image(
                                    painter = painterResource(id = resId),
                                    contentDescription = "${result.currency.name} flag",
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = result.currency.code,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = result.currency.name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = result.convertedAmount?.let {
                                "${result.currency.symbol}${
                                    NumberFormatter.formatAmount(it, 2)
                                }"
                            } ?: "-",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("multi_result_${result.currency.code}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurrencyAmountRow(
    row: CurrencyRow,
    index: Int,
    active: Boolean,
    onTextChange: (String) -> Unit,
    onCurrencyClick: () -> Unit,
    onRemove: (() -> Unit)?,
    focusRequester: FocusRequester
) {
    if (onRemove == null) {
        CurrencyAmountRowBody(row, index, active, onTextChange, onCurrencyClick, null, focusRequester)
        return
    }
    val dismissState = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RowShape)
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.remove),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        },
        modifier = Modifier.testTag("row_$index"),
        enableDismissFromStartToEnd = false,
        onDismiss = { onRemove() }
    ) {
        CurrencyAmountRowBody(row, index, active, onTextChange, onCurrencyClick, onRemove, focusRequester)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CurrencyAmountRowBody(
    row: CurrencyRow,
    index: Int,
    active: Boolean,
    onTextChange: (String) -> Unit,
    onCurrencyClick: () -> Unit,
    onRemove: (() -> Unit)?,
    focusRequester: FocusRequester
) {
    val colors = MaterialTheme.colorScheme
    val keyboardController = LocalSoftwareKeyboardController.current
    val code = row.currency?.code ?: ""
    val amountDescription = stringResource(R.string.currency_amount, code)
    val removeLabel = stringResource(R.string.remove_currency)
    var field by remember { mutableStateOf(TextFieldValue(row.text, TextRange(row.text.length))) }
    var selectAllOnTap by remember { mutableStateOf(false) }

    // Show values computed elsewhere (other rows, clearing) without disturbing the user's own edits.
    LaunchedEffect(row.text) {
        if (row.text != field.text) {
            field = TextFieldValue(row.text, TextRange(row.text.length))
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RowShape)
            .background(if (active) colors.primaryContainer else colors.surfaceContainerHigh)
            .then(if (active) Modifier.border(2.dp, colors.primary, RowShape) else Modifier)
            .semantics {
                if (onRemove != null) {
                    customActions = listOf(CustomAccessibilityAction(removeLabel) { onRemove(); true })
                }
            }
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (row.noRate) {
                Text(
                    text = stringResource(R.string.no_rate),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.testTag("no_rate_$index")
                )
            } else {
                BasicTextField(
                    value = field,
                    onValueChange = { edited ->
                        if (selectAllOnTap && edited.text == field.text) {
                            // The tap that focused a calculated row: select its value so typing replaces it.
                            selectAllOnTap = false
                            field = edited.copy(selection = TextRange(0, edited.text.length))
                        } else {
                            selectAllOnTap = false
                            // First keystroke in a calculated row replaces its value, selected or not.
                            val typed = if (active) edited.text else typedInto(field.text, edited.text)
                            // Keep the cursor beside the same digit when separators appear (#6, from PR #7).
                            val locale = Locale.getDefault()
                            val formatted = NumberFormatter.formatEditedInput(typed, locale)
                            field = if (active) {
                                fun map(offset: Int) = NumberFormatter.mapInputOffset(edited.text, formatted, offset, locale)
                                edited.copy(
                                    text = formatted,
                                    selection = TextRange(map(edited.selection.start), map(edited.selection.end)),
                                    composition = edited.composition?.let { TextRange(map(it.start), map(it.end)) }
                                )
                            } else {
                                TextFieldValue(formatted, TextRange(formatted.length))
                            }
                            if (formatted != row.text || !active) onTextChange(formatted)
                        }
                    },
                    textStyle = MaterialTheme.typography.headlineSmall.copy(
                        color = colors.onSurface,
                        fontWeight = if (active) FontWeight.Medium else FontWeight.Normal
                    ),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done
                    ),
                    cursorBrush = SolidColor(colors.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { if (it.isFocused && !active) selectAllOnTap = true }
                        .testTag(if (index == 0) "amount_input" else "amount_input_$index")
                        .semantics { contentDescription = amountDescription },
                    decorationBox = { innerTextField ->
                        Box {
                            if (field.text.isEmpty()) {
                                Text(
                                    text = "0",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            innerTextField()
                        }
                    }
                )
            }
        }

        // Clear only on the row being typed in, so the x has one meaning.
        if (active && row.text.isNotEmpty()) {
            IconButton(
                onClick = {
                    onTextChange("")
                    focusRequester.requestFocus()
                    keyboardController?.show()
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Clear,
                    contentDescription = stringResource(R.string.clear_search)
                )
            }
        }

        // Tap: pick a currency. Long-press on an extra row: remove it.
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .combinedClickable(onClick = onCurrencyClick, onLongClick = onRemove)
                .heightIn(min = 48.dp)
                .padding(horizontal = 12.dp)
                .testTag(
                    when (index) {
                        0 -> "source_currency_button"
                        1 -> "target_currency_button"
                        else -> "row_currency_$index"
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            row.currency?.let { FlagDrawables.getFlagResource(it.code) }?.let { resId ->
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = null,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = code,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurface
            )
        }
    }
}

/**
 * What the user typed into [before] to get [after]: the inserted characters, or "" for a deletion.
 * "92.37" -> "92.375" gives "5"; "92.37" -> "5" (whole value selected) gives "5"; "92.37" -> "92.3" gives "".
 */
internal fun typedInto(before: String, after: String): String {
    val prefix = before.commonPrefixWith(after).length
    val suffix = before.drop(prefix).commonSuffixWith(after.drop(prefix)).length
    return after.substring(prefix, after.length - suffix)
}

@Composable
private fun ConversionResultArea(
    error: String?,
    rowRate: RowRate?,
    rows: List<CurrencyRow>
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = ResultAreaHeight),
        contentAlignment = Alignment.Center
    ) {
        when {
            error != null -> ConversionError(error)
            rowRate != null -> RateLine(rowRate, rows)
            else -> ConversionEmpty()
        }
    }
}

@Composable
private fun ConversionEmpty() {
    Text(
        text = stringResource(R.string.enter_amount),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("placeholder_text")
    )
}

@Composable
private fun ConversionError(error: String) {
    Text(
        text = error,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun RateLine(rowRate: RowRate, rows: List<CurrencyRow>) {
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    val copyLabel = stringResource(R.string.copy_all_amounts)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "1 ${rowRate.from.code} = ${NumberFormatter.formatRate(rowRate.rate)} ${rowRate.to.code}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f, fill = false)
                .testTag("rate_text")
        )
        TextButton(
            onClick = {
                // Every row with an amount, e.g. "1,000 INR = 10.78 USD = 9.95 EUR".
                val copyText = rows
                    .filter { it.currency != null && it.text.isNotEmpty() }
                    .joinToString(" = ") { "${it.text} ${it.currency!!.code}" }
                clipboardManager.setText(AnnotatedString(copyText))
                Toast.makeText(context, R.string.result_copied, Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier
                .semantics { contentDescription = copyLabel }
                .testTag("copy_result_button")
        ) {
            Icon(
                imageVector = Icons.Default.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.copy_result))
        }
    }
}

@Composable
private fun formatLastSyncTimeComposable(timestamp: Long?): String {
    return when {
        timestamp == null -> stringResource(R.string.never_synced)
        else -> {
            val now = System.currentTimeMillis()
            val diff = now - timestamp
            when {
                diff < 60_000 -> stringResource(R.string.last_synced_just_now)
                diff < 3600_000 -> stringResource(R.string.last_synced_minutes, (diff / 60_000).toInt())
                else -> {
                    val sdf = java.text.SimpleDateFormat("MMM d, HH:mm", LocalLocale.current.platformLocale)
                    stringResource(R.string.last_synced_date, sdf.format(java.util.Date(timestamp)))
                }
            }
        }
    }
}

@Composable
fun RecentConversionItem(conversion: ConversionResult) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "${conversion.sourceCurrency.symbol}${
                        NumberFormatter.formatAmount(conversion.sourceAmount, 2)
                    } ${conversion.sourceCurrency.code}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "→ ${conversion.targetCurrency.symbol}${
                        NumberFormatter.formatAmount(conversion.targetAmount, 2)
                    } ${conversion.targetCurrency.code}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = conversion.targetCurrency.code,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
