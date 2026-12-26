package app.lawnchair.ui.preferences.destinations

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import app.lawnchair.gestures.handlers.SleepMode
import app.lawnchair.preferences.getAdapter
import app.lawnchair.preferences2.preferenceManager2
import app.lawnchair.slingshot.settings.SmallWinsSettings
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.GestureHandlerPreference
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.controls.ListPreference
import app.lawnchair.ui.preferences.components.controls.SwitchPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.GesturesSideDrawer
import com.android.launcher3.R

@Composable
fun GesturePreferences(
    modifier: Modifier = Modifier,
) {
    val prefs = preferenceManager2()
    val context = LocalContext.current
    var smallWins by remember { mutableStateOf(SmallWinsSettings.values(context)) }
    val hasProximity = remember {
        (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
            ?.getDefaultSensor(Sensor.TYPE_PROXIMITY) != null
    }
    PreferenceLayout(
        label = stringResource(id = R.string.slingshot_gestures),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(id = R.string.slingshot_gestures)) {
            SwitchPreference(
                checked = smallWins.ultraImmersive,
                onCheckedChange = {
                    smallWins = smallWins.copy(ultraImmersive = it)
                    SmallWinsSettings.setValues(context, smallWins)
                },
                label = stringResource(R.string.slingshot_ultra_immersive_title),
                description = stringResource(R.string.slingshot_ultra_immersive_desc),
            )
            SwitchPreference(
                checked = smallWins.faceDownScreenOff,
                onCheckedChange = {
                    smallWins = smallWins.copy(faceDownScreenOff = it)
                    SmallWinsSettings.setValues(context, smallWins)
                },
                label = stringResource(R.string.slingshot_face_down_title),
                description = if (hasProximity) {
                    stringResource(R.string.slingshot_face_down_desc)
                } else {
                    stringResource(R.string.slingshot_face_down_unavailable)
                },
                enabled = hasProximity,
            )
        }
        PreferenceGroup {
            Text(
                text = stringResource(R.string.slingshot_gesture_message_centre_help),
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            GestureHandlerPreference(
                adapter = prefs.doubleTapGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_double_tap),
            )
            GestureHandlerPreference(
                adapter = prefs.swipeUpGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_swipe_up),
            )
            GestureHandlerPreference(
                adapter = prefs.swipeDownGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_swipe_down),
            )
            GestureHandlerPreference(
                adapter = prefs.twoFingerSwipeUpGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_two_finger_swipe_up),
            )
            GestureHandlerPreference(
                adapter = prefs.twoFingerSwipeDownGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_two_finger_swipe_down),
            )
            GestureHandlerPreference(
                adapter = prefs.pinchInGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_pinch_in),
            )
            GestureHandlerPreference(
                adapter = prefs.pinchOutGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_pinch_out),
            )
            GestureHandlerPreference(
                adapter = prefs.rotateGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_rotate),
            )
            GestureHandlerPreference(
                adapter = prefs.leftEdgeSwipeGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_left_edge_swipe),
            )
            GestureHandlerPreference(
                adapter = prefs.rightEdgeSwipeGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_right_edge_swipe),
            )
            NavigationActionPreference(
                label = stringResource(id = R.string.side_drawer_label),
                destination = GesturesSideDrawer,
                subtitle = stringResource(id = R.string.side_drawer_settings_description),
            )
            GestureHandlerPreference(
                adapter = prefs.homePressGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_home_tap),
            )
            GestureHandlerPreference(
                adapter = prefs.backPressGestureHandler.getAdapter(),
                label = stringResource(id = R.string.gesture_back_tap),
            )
        }
        PreferenceGroup(heading = stringResource(id = R.string.sleep_mode_label)) {
            ListPreference(
                adapter = prefs.sleepMode.getAdapter(),
                entries = SleepMode.entries(),
                label = stringResource(id = R.string.sleep_mode_label),
            )
        }
    }
}
