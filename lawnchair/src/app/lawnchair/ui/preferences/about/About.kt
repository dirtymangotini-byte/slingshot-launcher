/*
 * Copyright 2022, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.ui.preferences.about

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.controls.ClickablePreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.AboutLicenses
import app.lawnchair.ui.preferences.navigation.SlingshotUpdate
import app.lawnchair.ui.preferences.navigation.SlingshotWhatsNew
import com.android.launcher3.BuildConfig
import com.android.launcher3.R

/** Slingshot About screen: version, what's new, updates, licence and Lawnchair credit. */
@Composable
fun About(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs: PreferenceManager = PreferenceManager.getInstance(context)

    PreferenceLayout(
        label = stringResource(id = R.string.about_label),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_launcher_home_comp),
                contentDescription = null,
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape),
            )
        }
        Text(
            text = stringResource(id = R.string.derived_app_name),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = if (prefs.hideVersionInfo.get()) {
                    prefs.pseudonymVersion.get() + " (pseudonym)"
                } else {
                    "${BuildConfig.VERSION_DISPLAY_NAME} (build ${BuildConfig.VERSION_CODE})"
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.combinedClickable(
                    onClick = {},
                    onLongClick = {
                        val commitUrl =
                            "https://github.com/dirtymangotini-byte/slingshot-launcher/commit/${BuildConfig.COMMIT_HASH}"
                        context.startActivity(Intent(Intent.ACTION_VIEW, commitUrl.toUri()))
                    },
                ),
            )
        }
        if (BuildConfig.DEBUG) {
            Text(
                text = stringResource(R.string.slingshot_debug_build_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
            )
        }
        PreferenceGroup {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_whats_new),
                subtitle = stringResource(R.string.slingshot_whats_new_desc),
                iconResource = R.drawable.ic_new_releases,
                destination = SlingshotWhatsNew,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_check_updates),
                subtitle = stringResource(R.string.slingshot_check_updates_desc),
                iconResource = R.drawable.ic_download,
                destination = SlingshotUpdate,
            )
        }
        PreferenceGroup(heading = stringResource(R.string.legal)) {
            NavigationActionPreference(
                label = stringResource(R.string.acknowledgements),
                iconResource = R.drawable.ic_about,
                destination = AboutLicenses,
            )
            ClickablePreference(
                label = stringResource(R.string.slingshot_about_credit),
                subtitle = stringResource(R.string.slingshot_about_credit_desc),
                iconResource = R.drawable.ic_github,
                onClick = {
                    val url = "https://github.com/LawnchairLauncher/lawnchair"
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                },
            )
        }
    }
}
