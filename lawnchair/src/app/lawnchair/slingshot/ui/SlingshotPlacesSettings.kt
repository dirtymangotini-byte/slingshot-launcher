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
package app.lawnchair.slingshot.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import app.lawnchair.preferences.preferenceManager
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.usage.GeoPoint
import app.lawnchair.usage.LocationSignal
import app.lawnchair.usage.Place
import app.lawnchair.usage.PlaceAccess
import app.lawnchair.usage.PlaceAccessState
import app.lawnchair.usage.PlaceLabel
import app.lawnchair.usage.PlaceStore
import app.lawnchair.usage.SlingshotUsage
import app.lawnchair.usage.UsageStore
import app.lawnchair.util.lifecycleState
import com.android.launcher3.R
import java.text.SimpleDateFormat
import java.time.ZoneId
import java.util.Date
import java.util.Locale

private fun locationSettingOn(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return true
    val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    return runCatching { manager?.isLocationEnabled == true }.getOrDefault(false)
}

private fun formatPlaceLastSeen(millis: Long?): String =
    if (millis == null || millis <= 0L) {
        ""
    } else {
        SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(millis))
    }

/** "About 350 m ..." or "About 2.4 km ..." from one point to another. */
@Composable
private fun distanceText(meters: Double?, fromHome: Boolean): String {
    if (meters == null) return stringResource(R.string.slingshot_places_distance_unknown)
    return if (meters < 1000.0) {
        stringResource(
            if (fromHome) R.string.slingshot_places_distance_home_m else R.string.slingshot_places_distance_here_m,
            meters.roundToInt(),
        )
    } else {
        stringResource(
            if (fromHome) R.string.slingshot_places_distance_home_km else R.string.slingshot_places_distance_here_km,
            meters / 1000.0,
        )
    }
}

private fun Double.roundToInt(): Int = kotlin.math.round(this).toInt()

/**
 * Small map with one dot per learned place, scaled to fit. Dots are placed by their relative
 * position, so two nearby places show as two separate dots.
 */
@Composable
private fun PlaceMiniMap(
    places: List<Place>,
    highlighted: Place,
    dotColor: Color,
    accentColor: Color,
    mapBackground: Color,
) {
    val mapLabel = stringResource(R.string.slingshot_places_map_desc)
    val description = stringResource(R.string.slingshot_places_map_desc_for, highlighted.name)
    val minLat = places.minOfOrNull { it.latitude } ?: highlighted.latitude
    val maxLat = places.maxOfOrNull { it.latitude } ?: highlighted.latitude
    val minLon = places.minOfOrNull { it.longitude } ?: highlighted.longitude
    val maxLon = places.maxOfOrNull { it.longitude } ?: highlighted.longitude
    val latSpan = (maxLat - minLat).coerceAtLeast(0.0008)
    val lonSpan = (maxLon - minLon).coerceAtLeast(0.0008)
    Canvas(
        modifier = Modifier
            .size(56.dp)
            .semantics { contentDescription = mapLabel + ". " + description },
    ) {
        drawRect(color = mapBackground)
        val pad = 8.dp.toPx()
        val width = size.width - pad * 2
        val height = size.height - pad * 2
        places.forEach { place ->
            val x = pad + (((place.longitude - minLon) / lonSpan).toFloat() * width)
            val y = pad + ((1f - ((place.latitude - minLat) / latSpan).toFloat()) * height)
            val isHighlighted = place.id == highlighted.id
            drawCircle(
                color = if (isHighlighted) accentColor else dotColor,
                radius = (if (isHighlighted) 5.dp else 3.5.dp).toPx(),
                center = Offset(x.coerceIn(pad, size.width - pad), y.coerceIn(pad, size.height - pad)),
            )
        }
    }
}

/**
 * Places screen: lists the places learned on this phone with launch count, last seen and a
 * distance hint and a small map. Places can be renamed or forgotten. Nothing leaves the phone.
 * The list updates on usage events; it does not poll.
 */
@Composable
fun SlingshotPlacesPreference(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = preferenceManager()
    val usageStore = remember { UsageStore.getInstance(context) }
    val placeStore = remember { PlaceStore.getInstance(context) }
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(usageStore) {
        val listener: () -> Unit = { tick++ }
        usageStore.addListener(listener)
        onDispose { usageStore.removeListener(listener) }
    }
    val resumed = lifecycleState().isAtLeast(Lifecycle.State.RESUMED)
    var locationPref by remember { mutableStateOf(prefs.usageLocationEnabled.get()) }
    var hasPermission by remember { mutableStateOf(LocationSignal.hasPermission(context)) }
    var locationOn by remember { mutableStateOf(locationSettingOn(context)) }
    LaunchedEffect(resumed) {
        if (resumed) {
            locationPref = prefs.usageLocationEnabled.get()
            hasPermission = LocationSignal.hasPermission(context)
            locationOn = locationSettingOn(context)
            tick++
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (granted && !prefs.usageLocationEnabled.get()) {
            prefs.usageLocationEnabled.set(true)
            locationPref = true
        }
        if (!granted) {
            runCatching { UsageStore.getInstance(context).stripLocations() }
        }
        tick++
    }
    val access = PlaceAccess.state(
        locationPrefOn = locationPref,
        permissionGranted = hasPermission,
        locationSettingOn = locationOn,
    )
    val places = remember(tick, access) {
        placeStore.apply(SlingshotUsage.learnPlaces(usageStore.getEvents(), ZoneId.systemDefault()))
    }
    val currentLocation: GeoPoint? = remember(tick, access) {
        if (access == PlaceAccessState.READY) LocationSignal.currentLocation(context) else null
    }
    val homePlace = places.firstOrNull { it.label == PlaceLabel.HOME }
    var renaming by remember { mutableStateOf<Place?>(null) }
    var forgetting by remember { mutableStateOf<Place?>(null) }

    PreferenceLayout(
        label = stringResource(R.string.slingshot_places_title),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.slingshot_places_title)) {
            Text(
                text = stringResource(R.string.slingshot_places_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        if (access.needsLocation) {
            PreferenceGroup(heading = stringResource(R.string.slingshot_places_location_heading)) {
                Text(
                    text = when (access) {
                        PlaceAccessState.NEED_LOCATION_SWITCH ->
                            stringResource(R.string.slingshot_places_need_location)
                        PlaceAccessState.NEED_PERMISSION ->
                            stringResource(R.string.slingshot_places_need_location)
                        PlaceAccessState.NEED_ANDROID_LOCATION ->
                            stringResource(R.string.slingshot_places_need_location_setting)
                        PlaceAccessState.READY -> ""
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                OutlinedButton(
                    onClick = {
                        when (access) {
                            PlaceAccessState.NEED_LOCATION_SWITCH -> {
                                prefs.usageLocationEnabled.set(true)
                                locationPref = true
                                if (!hasPermission) {
                                    permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                } else {
                                    tick++
                                }
                            }
                            PlaceAccessState.NEED_PERMISSION ->
                                permissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            PlaceAccessState.NEED_ANDROID_LOCATION -> runCatching {
                                context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                            }
                            PlaceAccessState.READY -> Unit
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).heightIn(min = 48.dp),
                ) {
                    Text(
                        when (access) {
                            PlaceAccessState.NEED_ANDROID_LOCATION ->
                                stringResource(R.string.slingshot_places_open_location_settings)
                            else -> stringResource(R.string.slingshot_places_allow_location)
                        },
                    )
                }
            }
        }

        PreferenceGroup(heading = stringResource(R.string.slingshot_places_heading)) {
            if (places.isEmpty()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        text = stringResource(R.string.slingshot_places_empty_title),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.slingshot_places_empty_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val dotColor = MaterialTheme.colorScheme.onSurfaceVariant
                val accentColor = MaterialTheme.colorScheme.primary
                val mapBackground = MaterialTheme.colorScheme.surfaceVariant
                places.forEach { place ->
                    val launchesText = context.resources.getQuantityString(
                        R.plurals.slingshot_places_launches,
                        place.launches,
                        place.launches,
                    )
                    val lastSeenFormatted = formatPlaceLastSeen(place.lastLaunch)
                    val lastSeenText = if (lastSeenFormatted.isEmpty()) {
                        stringResource(R.string.slingshot_places_never_seen)
                    } else {
                        stringResource(R.string.slingshot_places_last_seen, lastSeenFormatted)
                    }
                    val distance = when {
                        currentLocation != null -> SlingshotUsage.distanceMeters(
                            place.latitude,
                            place.longitude,
                            currentLocation.latitude,
                            currentLocation.longitude,
                        )
                        homePlace != null && homePlace.id != place.id -> SlingshotUsage.distanceMeters(
                            place.latitude,
                            place.longitude,
                            homePlace.latitude,
                            homePlace.longitude,
                        )
                        else -> null
                    }
                    val fromHome = currentLocation == null && homePlace != null && homePlace.id != place.id
                    val distanceHint = distanceText(distance, fromHome)
                    val renameLabel = stringResource(R.string.slingshot_places_rename, place.name)
                    val forgetLabel = stringResource(R.string.slingshot_places_forget, place.name)
                    val rowLabel = stringResource(
                        R.string.slingshot_places_row_label,
                        place.name,
                        launchesText,
                        lastSeenText,
                        distanceHint,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        PlaceMiniMap(
                            places = places,
                            highlighted = place,
                            dotColor = dotColor,
                            accentColor = accentColor,
                            mapBackground = mapBackground,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .semantics(mergeDescendants = true) { contentDescription = rowLabel },
                        ) {
                            Text(
                                text = place.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = launchesText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = lastSeenText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = distanceHint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.End,
                        ) {
                            TextButton(
                                onClick = { renaming = place },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(renameLabel, maxLines = 1)
                            }
                            TextButton(
                                onClick = { forgetting = place },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(forgetLabel, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }

    renaming?.let { place ->
        var name by remember(place.id) { mutableStateOf(placeStore.book().customName(place.id).orEmpty()) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text(stringResource(R.string.slingshot_places_rename_title, place.name)) },
            text = {
                Column {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.slingshot_places_rename_hint)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        text = stringResource(R.string.slingshot_places_rename_note, place.name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        placeStore.rename(place, name)
                        renaming = null
                        tick++
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.slingshot_places_rename_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { renaming = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.slingshot_effect_cancel))
                }
            },
        )
    }

    forgetting?.let { place ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.slingshot_places_forget_title, place.name)) },
            text = { Text(stringResource(R.string.slingshot_places_forget_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        placeStore.forget(place)
                        forgetting = null
                        tick++
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.slingshot_places_forget_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { forgetting = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(R.string.slingshot_effect_cancel))
                }
            },
        )
    }
}
