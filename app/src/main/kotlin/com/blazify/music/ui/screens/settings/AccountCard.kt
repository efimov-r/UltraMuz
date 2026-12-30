/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.settings

import android.webkit.CookieManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.blazify.music.R
import com.blazify.music.constants.AccountChannelHandleKey
import com.blazify.music.constants.AccountEmailKey
import com.blazify.music.constants.InnerTubeCookieKey
import com.blazify.music.ui.component.DefaultDialog
import com.blazify.music.utils.rememberPreference
import com.blazify.music.utils.reportException
import com.blazify.music.viewmodels.AccountSettingsViewModel
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Who is signed in, at the top of the account sheet and of settings, with logging out at the
 * end of the row. Signed out, the card offers to add an account.
 *
 * The line under the name is the channel's handle, so it is plain which of an account's
 * channels was chosen at sign-in.
 */
@Composable
internal fun AccountCard(
    isLoggedIn: Boolean,
    name: String,
    photo: String?,
    onAddAccount: () -> Unit,
    onLoggedOut: () -> Unit = {},
) {
    var showLogout by remember { mutableStateOf(false) }
    if (showLogout) {
        LogoutDialog(
            onDismiss = { showLogout = false },
            onDone = {
                showLogout = false
                onLoggedOut()
            },
        )
    }
    val (email) = rememberPreference(AccountEmailKey, "")
    val (handle) = rememberPreference(AccountChannelHandleKey, "")
    val detail = if (isLoggedIn) handle.ifBlank { email } else stringResource(R.string.accounts_sign_in_hint)

    // Adding starts from an empty sign-in page; otherwise Google sees a sign-in the page
    // kept from an earlier try and hands that account straight back.
    val addAccount = {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        onAddAccount()
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !isLoggedIn, onClick = addAccount)
                    .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        ) {
            if (isLoggedIn && photo != null) {
                AsyncImage(
                    model = photo,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(CircleShape),
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier =
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                ) {
                    Icon(
                        painter = painterResource(if (isLoggedIn) R.drawable.person else R.drawable.add),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLoggedIn) name else stringResource(R.string.accounts_add_account),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail.isNotBlank()) {
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // An icon rather than the word, which left room for only the first few letters
            // of the name.
            if (isLoggedIn) {
                IconButton(onClick = { showLogout = true }) {
                    Icon(
                        painter = painterResource(R.drawable.logout),
                        contentDescription = stringResource(R.string.action_logout),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/**
 * Logging out, asked first: keep what was synced from the account in the library, or
 * clear it. Downloads stay either way.
 */
@Composable
private fun LogoutDialog(
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel: AccountSettingsViewModel = hiltViewModel()
    val (_, onInnerTubeCookieChange) = rememberPreference(InnerTubeCookieKey, "")
    DefaultDialog(
        onDismiss = onDismiss,
        title = { Text(stringResource(R.string.logout_dialog_title)) },
        content = {
            Text(
                text = stringResource(R.string.logout_dialog_message),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(horizontal = 18.dp),
            )
        },
        buttons = {
            TextButton(
                onClick = {
                    scope.launch {
                        try {
                            // Forget the account first, so no sync puts songs back while clearing.
                            viewModel.logoutAndClearLibraryData(context)
                        } catch (e: Exception) {
                            Timber.e(e, "Logout: clearing library data failed, logging out anyway")
                            reportException(e)
                        }
                        onInnerTubeCookieChange("")
                        onDone()
                    }
                },
            ) {
                Text(stringResource(R.string.logout_clear))
            }
            TextButton(
                onClick = {
                    scope.launch {
                        viewModel.logoutKeepData(context, onInnerTubeCookieChange)
                        onDone()
                    }
                },
            ) {
                Text(stringResource(R.string.logout_keep))
            }
        },
    )
}
