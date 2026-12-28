/*
 * Copyright 2026 Slingshot contributors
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
package app.lawnchair.slingshot.home

import android.Manifest
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.core.app.ActivityOptionsCompat
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slingshot 2.0.34 regression: MessageCentreScreen calls rememberLauncherForActivityResult on
 * the home page, which crashed 2.0.33 on launch because the launcher page had no
 * ActivityResultRegistryOwner. This composes the same provider path the launcher uses for
 * every home page and registers a real launcher contract through it.
 */
class HomePagesActivityResultTest {

    private class RecordingOwner : ActivityResultRegistryOwner {
        var launchedPermission: String? = null
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?,
            ) {
                launchedPermission = input as? String
            }
        }
    }

    private class UnitApplier : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }

    @Test
    fun `home page provider supplies a registry owner so the message page launcher registers`() =
        runBlocking {
            val owner = RecordingOwner()
            val recomposer = Recomposer(coroutineContext)
            val composition = Composition(UnitApplier(), recomposer)
            var seenOwner: ActivityResultRegistryOwner? = null
            var permissionLauncher: ManagedActivityResultLauncher<String, Boolean>? = null
            composition.setContent {
                SlingshotHomePages.SlingshotHomePageProviders(owner) {
                    seenOwner = LocalActivityResultRegistryOwner.current
                    permissionLauncher = rememberLauncherForActivityResult(
                        ActivityResultContracts.RequestPermission(),
                    ) {}
                }
            }
            assertSame(owner, seenOwner)
            permissionLauncher!!.launch(Manifest.permission.POST_NOTIFICATIONS)
            assertEquals(Manifest.permission.POST_NOTIFICATIONS, owner.launchedPermission)
            composition.dispose()
            recomposer.cancel()
        }

    @Test
    fun `every compose home page uses the provider with the launcher result owner`() {
        val pages = File(
            "lawnchair/src/app/lawnchair/slingshot/home/SlingshotHomePages.kt",
        ).readText()
        assertTrue(pages.contains("val resultOwner = SlingshotActivityResults.ownerFor(launcher)"))
        assertTrue(pages.contains("SlingshotHomePageProviders(resultOwner)"))
        assertTrue(pages.contains("LocalActivityResultRegistryOwner provides resultOwner"))
        // Messages, News and Now all go through addComposePage with the launcher.
        assertTrue(pages.contains("addComposePage(page, launcher, MESSAGES_TAG)"))
        assertTrue(pages.contains("addComposePage(page, launcher, NEWS_TAG)"))
        assertTrue(pages.contains("addComposePage(page, launcher, NOW_TAG)"))
        // The launcher forwards results back to the owner registry.
        val launcher = File("lawnchair/src/app/lawnchair/LawnchairLauncher.kt").readText()
        assertTrue(launcher.contains("SlingshotActivityResults.dispatchActivityResult("))
        assertTrue(launcher.contains("SlingshotActivityResults.dispatchPermissionResult("))
        // The standalone Message centre Activity keeps its ComponentActivity registry owner.
        val activity = File(
            "lawnchair/src/app/lawnchair/slingshot/integrations/messages/SlingshotMessagesActivity.kt",
        ).readText()
        assertTrue(activity.contains("class SlingshotMessagesActivity : ComponentActivity()"))
        assertTrue(activity.contains("setContent {"))
    }
}
