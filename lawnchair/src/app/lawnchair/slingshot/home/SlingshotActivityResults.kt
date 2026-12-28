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

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import androidx.core.app.ActivityOptionsCompat
import java.util.WeakHashMap

/**
 * Slingshot 2.0.34: the launcher is a plain Activity, not a ComponentActivity, so it has no
 * ActivityResultRegistryOwner of its own. Compose pages added to the home pager still need one
 * for rememberLauncherForActivityResult. This owner keeps a registry per launcher Activity and
 * sends its results back from the launcher's onActivityResult and onRequestPermissionsResult.
 */
class SlingshotActivityResultOwner(
    private val activity: Activity,
) : ActivityResultRegistryOwner {

    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            val synchronous = contract.getSynchronousResult(activity, input)
            if (synchronous != null) {
                Handler(Looper.getMainLooper()).post {
                    dispatchResult(requestCode, synchronous.value)
                }
                return
            }
            val intent = contract.createIntent(activity, input)
            var optionsBundle: Bundle? = null
            if (intent.extras != null && intent.extras?.classLoader == null) {
                intent.setExtrasClassLoader(activity.classLoader)
            }
            val optionsExtra = intent.getBundleExtra(
                ActivityResultContracts.StartActivityForResult.EXTRA_ACTIVITY_OPTIONS_BUNDLE,
            )
            if (optionsExtra != null) {
                optionsBundle = optionsExtra
                intent.removeExtra(
                    ActivityResultContracts.StartActivityForResult.EXTRA_ACTIVITY_OPTIONS_BUNDLE,
                )
            } else if (options != null) {
                optionsBundle = options.toBundle()
            }
            if (intent.action ==
                ActivityResultContracts.RequestMultiplePermissions.ACTION_REQUEST_PERMISSIONS
            ) {
                val permissions = intent.getStringArrayExtra(
                    ActivityResultContracts.RequestMultiplePermissions.EXTRA_PERMISSIONS,
                ) ?: emptyArray()
                ActivityCompat.requestPermissions(activity, permissions, requestCode)
            } else {
                ActivityCompat.startActivityForResult(activity, intent, requestCode, optionsBundle)
            }
        }
    }

    override val activityResultRegistry: ActivityResultRegistry
        get() = registry

    /** Returns true when a Compose page started this request code. */
    internal fun dispatchActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ): Boolean = registry.dispatchResult(requestCode, resultCode, data)

    /** Returns true when a Compose page asked for this permission request code. */
    internal fun dispatchPermissionResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ): Boolean {
        val data = Intent()
            .putExtra(
                ActivityResultContracts.RequestMultiplePermissions.EXTRA_PERMISSIONS,
                permissions,
            )
            .putExtra(
                ActivityResultContracts.RequestMultiplePermissions.EXTRA_PERMISSION_GRANT_RESULTS,
                grantResults,
            )
        return registry.dispatchResult(requestCode, Activity.RESULT_OK, data)
    }
}

/** Keeps one result owner per launcher Activity, like ComponentActivity keeps its own registry. */
object SlingshotActivityResults {
    private val owners = WeakHashMap<Activity, SlingshotActivityResultOwner>()

    @JvmStatic
    fun ownerFor(activity: Activity): SlingshotActivityResultOwner = synchronized(owners) {
        owners.getOrPut(activity) { SlingshotActivityResultOwner(activity) }
    }

    @JvmStatic
    fun dispatchActivityResult(
        activity: Activity,
        requestCode: Int,
        resultCode: Int,
        data: Intent?,
    ): Boolean {
        val owner = synchronized(owners) { owners[activity] } ?: return false
        return owner.dispatchActivityResult(requestCode, resultCode, data)
    }

    @JvmStatic
    fun dispatchPermissionResult(
        activity: Activity,
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ): Boolean {
        val owner = synchronized(owners) { owners[activity] } ?: return false
        return owner.dispatchPermissionResult(requestCode, permissions, grantResults)
    }
}
