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
) {
    // The boxes keep what was typed (an empty seconds box stays empty); outside changes, such as stepping to
    // another section, replace it.
    var minutes by remember { mutableStateOf(MinutesSeconds.split(value).first) }
    var seconds by remember { mutableStateOf(MinutesSeconds.split(value).second) }
    LaunchedEffect(value) {
        if (value != MinutesSeconds.join(minutes, seconds)) {
            val (m, s) = MinutesSeconds.split(value)
            minutes = m
            seconds = s
        }
    }
    val secondsError = !MinutesSeconds.secondsValid(seconds)
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedTextField(
                minutes,
                { text ->
                    minutes = text.filter(Char::isDigit).take(4)
                    onChange(MinutesSeconds.join(minutes, seconds))
                },
                isError = error != null,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                modifier = Modifier.weight(1f).semantics { contentDescription = "$label, minutes" },
            )
            Text("m", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(end = 8.dp))
            OutlinedTextField(
                seconds,
                { text ->
                    seconds = text.filter(Char::isDigit).take(2)
                    onChange(MinutesSeconds.join(minutes, seconds))
                },
                isError = error != null || secondsError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.NumberPassword,
                    imeAction = if (lastField) ImeAction.Done else ImeAction.Next,
                ),
                textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.End),
                modifier = Modifier.weight(1f).semantics { contentDescription = "$label, seconds" },
            )
            Text("s", style = MaterialTheme.typography.titleMedium)
        }
        val message = if (secondsError) "Seconds go up to 59" else error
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
        }
    }
}
