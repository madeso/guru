package com.madeso.guru.ui.presets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector
import com.madeso.guru.domain.ActivityType
import com.madeso.guru.domain.PresetIcon
import com.madeso.guru.ui.common.icon

/** The icon to show for a preset; [PresetIcon.ACTIVITY] uses the activity type's icon. */
fun PresetIcon.imageFor(type: ActivityType): ImageVector = when (this) {
    PresetIcon.ACTIVITY -> type.icon
    PresetIcon.STAR -> Icons.Filled.Star
    PresetIcon.HEART -> Icons.Filled.Favorite
    PresetIcon.HOME -> Icons.Filled.Home
    PresetIcon.WORK -> Icons.Filled.Work
    PresetIcon.SCHOOL -> Icons.Filled.School
    PresetIcon.SUN -> Icons.Filled.WbSunny
    PresetIcon.MOON -> Icons.Filled.Bedtime
    PresetIcon.FIRE -> Icons.Filled.LocalFireDepartment
    PresetIcon.TROPHY -> Icons.Filled.EmojiEvents
    PresetIcon.TIMER -> Icons.Filled.Timer
    PresetIcon.PARK -> Icons.Filled.Park
    PresetIcon.WATER -> Icons.Filled.WaterDrop
    PresetIcon.PET -> Icons.Filled.Pets
    PresetIcon.BOLT -> Icons.Filled.Bolt
    PresetIcon.FLAG -> Icons.Filled.Flag
}
