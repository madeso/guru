package com.madeso.guru.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.MinutesSeconds
import com.madeso.guru.ui.theme.GuruTheme

/**
 * A duration entered as "[ ] m [ ] s": separate minute and second boxes with number keyboards, so nobody has to type a colon.
 * [value] and [onChange] use "m:ss" text ([MinutesSeconds]); [error] is shown under the boxes.
 */
@Composable
fun MinutesSecondsField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    lastField: Boolean = false,
) = TwoUnitField(label, value, onChange, modifier, error, lastField, TimePart("m", "minutes", digits = 4), TimePart("s", "seconds", max = 59))

/** A time of day entered as "[ ] h [ ] m", like [MinutesSecondsField]; [value] and [onChange] use "h:mm" text. */
@Composable
fun HoursMinutesField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    lastField: Boolean = false,
) = TwoUnitField(label, value, onChange, modifier, error, lastField, TimePart("h", "hours", max = 23), TimePart("m", "minutes", max = 59))

private class TimePart(val symbol: String, val name: String, val digits: Int = 2, val max: Int? = null) {
    fun tooHigh(text: String) = max != null && text.isNotEmpty() && (text.toIntOrNull() ?: Int.MAX_VALUE) > max
    val tooHighMessage get() = "${name.replaceFirstChar(Char::uppercase)} go up to $max"
}

@Composable
private fun TwoUnitField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier,
    error: String?,
    lastField: Boolean,
    first: TimePart,
    second: TimePart,
) {
    // The boxes keep what was typed (an empty second box stays empty); outside changes, such as stepping to
    // another section, replace it.
    var a by remember { mutableStateOf(MinutesSeconds.split(value).first) }
    var b by remember { mutableStateOf(MinutesSeconds.split(value).second) }
    LaunchedEffect(value) {
        if (value != MinutesSeconds.join(a, b)) {
            val (x, y) = MinutesSeconds.split(value)
            a = x
            b = y
        }
    }
    val firstError = first.tooHigh(a)
    val secondError = second.tooHigh(b)
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                a,
                { text ->
                    a = text.filter(Char::isDigit).take(first.digits)
                    onChange(MinutesSeconds.join(a, b))
                },
                isError = error != null || firstError,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f).semantics { contentDescription = "$label, ${first.name}" },
            )
            Text(first.symbol, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 8.dp))
            OutlinedTextField(
                b,
                { text ->
                    b = text.filter(Char::isDigit).take(second.digits)
                    onChange(MinutesSeconds.join(a, b))
                },
                isError = error != null || secondError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = if (lastField) ImeAction.Done else ImeAction.Next,
                ),
                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
                modifier = Modifier.weight(1f).semantics { contentDescription = "$label, ${second.name}" },
            )
            Text(second.symbol, style = MaterialTheme.typography.titleMedium)
        }
        val message = when {
            firstError -> first.tooHighMessage
            secondError -> second.tooHighMessage
            else -> error
        }
        if (message != null) {
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun MinutesSecondsFieldPreview() {
    GuruTheme {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MinutesSecondsField("Time", "1:30", {})
            MinutesSecondsField("Fastest pace (/km)", "4:75", {})
            HoursMinutesField("Time (optional)", "7:30", {}, lastField = true)
        }
    }
}
