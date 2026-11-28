package com.madeso.guru.ui.intervals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.madeso.guru.domain.Intervals
import com.madeso.guru.domain.SectionGoal

/** Colors offered for section types. */
val SectionColors: List<Int> = listOf(
    0xFFD32F2F, 0xFFF57C00, 0xFFFBC02D, 0xFF7CB342, 0xFF388E3C,
    0xFF00897B, 0xFF1976D2, 0xFF5E35B1, 0xFFC2185B, 0xFF616161,
).map { it.toInt() }

/**
 * The colored bar drawn under an interval's name: one piece per section in its color, as wide as its share of
 * the interval (see [Intervals.barWeights]). With [current], sections before it are dimmed.
 */
@Composable
fun IntervalBar(
    sections: List<Pair<Int, SectionGoal>>,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    current: Int? = null,
) {
    val weights = Intervals.barWeights(sections.map { it.second })
    Row(modifier.fillMaxWidth().height(height).clip(androidx.compose.foundation.shape.RoundedCornerShape(height / 2))) {
        sections.forEachIndexed { i, (color, _) ->
            val weight = weights[i]
            if (weight > 0f) {
                Box(
                    Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .alpha(if (current != null && i < current) 0.35f else 1f)
                        .padding(end = if (i < sections.lastIndex) 1.dp else 0.dp)
                        .background(Color(color)),
                )
            }
        }
    }
}
