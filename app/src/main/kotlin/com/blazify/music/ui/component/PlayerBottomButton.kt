/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blazify.music.R
import com.blazify.music.utils.makeTimeString

/**
 * What the sleep timer's button says: its name, or while it runs the time left. A timer that counts
 * songs has no time, and with the time alone the button had nothing under it.
 */
@Composable
fun sleepTimerLabel(
    enabled: Boolean,
    songsLeft: Int,
    timeLeft: Long,
): String =
    when {
        !enabled -> stringResource(R.string.sleep_timer)
        songsLeft > 0 -> pluralStringResource(R.plurals.n_song, songsLeft, songsLeft)
        else -> makeTimeString(timeLeft)
    }

/**
 * One button of the player's bottom row: queue, sleep timer, lyrics.
 *
 * The icon sits above its name so the row reads as three equal columns rather
 * than three labels of different widths, and so a running sleep timer is legible
 * at a glance. Queue and lyrics open something over the player and are never
 * active; lyrics is pale and does nothing while the song has none.
 */
@Composable
fun PlayerBottomButton(
    icon: Int,
    label: String,
    active: Boolean,
    tint: Color,
    activeTint: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
    onClick: () -> Unit,
) {
    val color = if (active) activeTint else tint.copy(alpha = if (enabled) 0.85f else 0.4f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier =
            modifier
                // No ripple and no shape behind it: on a player whose
                // background is album art, a grey rectangle flashing under a
                // label is louder than the thing it is meant to acknowledge.
                // The colour change is the acknowledgement.
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() },
                    enabled = enabled,
                    onClick = onClick,
                )
                .padding(vertical = 6.dp, horizontal = 4.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription ?: label,
            tint = color,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}
