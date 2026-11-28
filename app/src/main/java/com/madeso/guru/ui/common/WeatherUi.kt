package com.madeso.guru.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Dehaze
import androidx.compose.material.icons.filled.FilterDrama
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Thunderstorm
import androidx.compose.material.icons.filled.Umbrella
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.ActivityWeather
import com.madeso.guru.domain.OpenMeteo
import com.madeso.guru.domain.UnitSystem
import com.madeso.guru.domain.WeatherCondition
import com.madeso.guru.domain.WeatherFormat
import com.madeso.guru.domain.WeatherSource
import com.madeso.guru.ui.theme.GuruTheme

val WeatherCondition.icon: ImageVector
    get() = when (this) {
        WeatherCondition.CLEAR, WeatherCondition.MAINLY_CLEAR -> Icons.Filled.WbSunny
        WeatherCondition.PARTLY_CLOUDY -> Icons.Filled.FilterDrama
        WeatherCondition.OVERCAST -> Icons.Filled.Cloud
        WeatherCondition.FOG -> Icons.Filled.Dehaze
        WeatherCondition.DRIZZLE -> Icons.Filled.Grain
        WeatherCondition.RAIN -> Icons.Filled.Umbrella
        WeatherCondition.SNOW -> Icons.Filled.AcUnit
        WeatherCondition.THUNDERSTORM -> Icons.Filled.Thunderstorm
    }

/**
 * Weather during an activity: condition, temperature with what it felt like, and wind. Without weather it
 * offers [onLookUp] when the lookup is possible, or explains [hint] otherwise.
 */
@Composable
fun WeatherCard(
    weather: ActivityWeather?,
    units: UnitSystem,
    onLookUp: (() -> Unit)?,
    hint: String?,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Weather", style = MaterialTheme.typography.titleSmall)
            if (weather == null) {
                hint?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    weather.condition?.let {
                        Icon(it.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.size(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            listOfNotNull(
                                weather.condition?.label,
                                weather.temperatureC?.let { WeatherFormat.temperature(it, units) },
                            ).joinToString(" • ").ifEmpty { "No conditions recorded" },
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        weather.feelsLikeC?.let {
                            Text(
                                "Felt like ${WeatherFormat.temperature(it, units)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                WeatherFormat.wind(weather, units)?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Air, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    if (weather.source == WeatherSource.OPEN_METEO) OpenMeteo.ATTRIBUTION else "Entered by you",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (onLookUp != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onLookUp) { Text(if (weather == null) "Look up weather" else "Look up again") }
            }
        }
    }
}

/** Condition icon and temperature, small enough for a list row. */
@Composable
fun WeatherBadge(weather: ActivityWeather, units: UnitSystem, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            weather.condition?.icon ?: Icons.Filled.Thermostat,
            contentDescription = weather.condition?.label,
            modifier = Modifier.size(14.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        weather.temperatureC?.let {
            Text(
                WeatherFormat.temperature(it, units),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 2.dp),
            )
        }
    }
}

@Preview
@Composable
private fun WeatherCardPreview() {
    GuruTheme {
        WeatherCard(
            ActivityWeather(code = 2, temperatureC = 8.4, feelsLikeC = 4.9, windSpeedMps = 6.2, windGustMps = 11.0, windDirectionDegrees = 300, source = WeatherSource.OPEN_METEO),
            UnitSystem.METRIC,
            onLookUp = {},
            hint = null,
        )
    }
}
