/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.component

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.blazify.music.R

/** This app's own repository: its updates, problem reports and stars all go here. */
const val PROJECT_REPO = "efimov-r/UltraMuz"
const val PROJECT_URL = "https://github.com/$PROJECT_REPO"
private const val UPSTREAM_URL = "https://github.com/rajendra7169/blazify"

/** Who makes this app and, right under, the app it is built on, each opening its own repository. */
@Composable
fun ProjectLinks(useLowContrast: Boolean = false) {
    val uriHandler = LocalUriHandler.current
    Material3SettingsGroup(
        items = listOf(
            Material3SettingsItem(
                title = { Text("efimov-r") },
                description = { Text(stringResource(R.string.about_developer_role)) },
                icon = painterResource(R.drawable.github),
                onClick = { runCatching { uriHandler.openUri(PROJECT_URL) } },
            ),
            Material3SettingsItem(
                title = { Text("Blazify") },
                description = { Text(stringResource(R.string.about_built_on)) },
                icon = painterResource(R.drawable.github),
                onClick = { runCatching { uriHandler.openUri(UPSTREAM_URL) } },
            ),
        ),
        useLowContrast = useLowContrast,
    )
}
