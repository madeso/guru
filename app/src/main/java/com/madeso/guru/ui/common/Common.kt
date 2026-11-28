package com.madeso.guru.ui.common

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Accessible
import androidx.compose.material.icons.automirrored.filled.AccessibleForward
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.DownhillSkiing
import androidx.compose.material.icons.filled.ElectricBike
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.IceSkating
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Nightlife
import androidx.compose.material.icons.filled.NordicWalking
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material.icons.filled.RollerSkating
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Skateboarding
import androidx.compose.material.icons.filled.Snowboarding
import androidx.compose.material.icons.filled.Snowshoeing
import androidx.compose.material.icons.filled.Sports
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SportsGolf
import androidx.compose.material.icons.filled.SportsGymnastics
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.SportsTennis
import androidx.compose.material.icons.filled.SportsVolleyball
import androidx.compose.material.icons.filled.Stairs
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.madeso.guru.GuruApplication
import com.madeso.guru.domain.ActivityCategory
import com.madeso.guru.domain.ActivityType
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

inline fun <reified VM : ViewModel> guruViewModelFactory(
    crossinline create: (GuruApplication, SavedStateHandle) -> VM,
): ViewModelProvider.Factory = viewModelFactory {
    initializer { create(this[APPLICATION_KEY] as GuruApplication, createSavedStateHandle()) }
}

/**
 * Screen actions go in [menu], shown behind a hamburger button with icon and label. [actions] is only for
 * a screen's primary text action, such as Save in an editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitleTopBar(title: String, menu: List<MenuAction> = emptyList(), actions: @Composable () -> Unit = {}) {
    TopAppBar(title = { Text(title) }, actions = {
        actions()
        TopBarMenu(menu)
    })
}

/** See [TitleTopBar] for [menu] and [actions]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackTopBar(
    title: String,
    onBack: () -> Unit,
    menu: List<MenuAction> = emptyList(),
    actions: @Composable () -> Unit = {},
) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = {
            actions()
            TopBarMenu(menu)
        },
    )
}

val ActivityType.icon: ImageVector
    get() = when (this) {
        ActivityType.RUN -> Icons.AutoMirrored.Filled.DirectionsRun
        ActivityType.HIKE -> Icons.Filled.Hiking
        ActivityType.TRAIL_RUN -> Icons.Filled.Terrain
        ActivityType.WHEELCHAIR -> Icons.AutoMirrored.Filled.AccessibleForward
        ActivityType.WALK -> Icons.AutoMirrored.Filled.DirectionsWalk

        ActivityType.CYCLE, ActivityType.GRAVEL_RIDE -> Icons.AutoMirrored.Filled.DirectionsBike
        ActivityType.E_BIKE_RIDE, ActivityType.E_MOUNTAIN_BIKE_RIDE -> Icons.Filled.ElectricBike
        ActivityType.MOUNTAIN_BIKE_RIDE, ActivityType.VELOMOBILE -> Icons.Filled.PedalBike
        ActivityType.HANDCYCLE -> Icons.AutoMirrored.Filled.Accessible

        ActivityType.ICE_SKATE -> Icons.Filled.IceSkating
        ActivityType.NORDIC_SKI, ActivityType.ROLLER_SKI -> Icons.Filled.NordicWalking
        ActivityType.ALPINE_SKI, ActivityType.BACKCOUNTRY_SKI -> Icons.Filled.DownhillSkiing
        ActivityType.SNOWBOARD -> Icons.Filled.Snowboarding
        ActivityType.SNOWSHOE -> Icons.Filled.Snowshoeing

        ActivityType.GOLF -> Icons.Filled.SportsGolf
        ActivityType.BADMINTON, ActivityType.TENNIS, ActivityType.PADEL, ActivityType.PICKLEBALL,
        ActivityType.SQUASH, ActivityType.TABLE_TENNIS, ActivityType.RACQUETBALL -> Icons.Filled.SportsTennis
        ActivityType.ELLIPTICAL, ActivityType.WEIGHT_TRAINING -> Icons.Filled.FitnessCenter
        ActivityType.BASKETBALL -> Icons.Filled.SportsBasketball
        ActivityType.INLINE_SKATE -> Icons.Filled.RollerSkating
        ActivityType.SKATEBOARDING -> Icons.Filled.Skateboarding
        ActivityType.STAIR_STEPPER -> Icons.Filled.Stairs
        ActivityType.ROCK_CLIMB -> Icons.Filled.Landscape
        ActivityType.FOOTBALL -> Icons.Filled.SportsSoccer
        ActivityType.VOLLEYBALL -> Icons.Filled.SportsVolleyball
        ActivityType.CROSSFIT, ActivityType.HIIT -> Icons.Filled.SportsGymnastics
        ActivityType.YOGA, ActivityType.PILATES -> Icons.Filled.SelfImprovement
        ActivityType.DANCE -> Icons.Filled.Nightlife
        ActivityType.CRICKET -> Icons.Filled.SportsCricket
        ActivityType.OTHER -> Icons.Filled.Sports
    }

val ActivityCategory.icon: ImageVector
    get() = when (this) {
        ActivityCategory.FOOT -> Icons.AutoMirrored.Filled.DirectionsRun
        ActivityCategory.CYCLE -> Icons.AutoMirrored.Filled.DirectionsBike
        ActivityCategory.WINTER -> Icons.Filled.DownhillSkiing
        ActivityCategory.OTHER -> Icons.Filled.Sports
    }

private val dateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

fun formatDateTime(epochMs: Long): String =
    dateTimeFormatter.format(Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()))
