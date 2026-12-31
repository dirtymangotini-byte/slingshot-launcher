package app.lawnchair.ui.preferences.destinations

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.lawnchair.ui.preferences.LocalIsExpandedScreen
import app.lawnchair.ui.preferences.components.NavigationActionPreference
import app.lawnchair.ui.preferences.components.layout.PreferenceGroup
import app.lawnchair.ui.preferences.components.layout.PreferenceLayout
import app.lawnchair.ui.preferences.navigation.SlingshotPredictionData
import app.lawnchair.ui.preferences.navigation.SlingshotPredictionPlaces
import app.lawnchair.ui.preferences.navigation.SlingshotPredictionRules
import com.android.launcher3.R

/**
 * Slingshot 2.0.23: Predictions screen. There is one source for Most used and Predicted:
 * Slingshot's own on-phone usage history. The old Lawnchair and system suggestion choices
 * are gone.
 */
@Composable
fun PredictionsPreferences(
    modifier: Modifier = Modifier,
) {
    PreferenceLayout(
        label = stringResource(id = R.string.slingshot_prediction_predictions_search),
        backArrowVisible = !LocalIsExpandedScreen.current,
        modifier = modifier,
    ) {
        PreferenceGroup(heading = stringResource(R.string.slingshot_prediction_predictions_search)) {
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_prediction_data_title),
                subtitle = stringResource(R.string.slingshot_prediction_data_desc),
                destination = SlingshotPredictionData,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_app_rules_title),
                subtitle = stringResource(R.string.slingshot_app_rules_desc),
                destination = SlingshotPredictionRules,
            )
            NavigationActionPreference(
                label = stringResource(R.string.slingshot_places_title),
                subtitle = stringResource(R.string.slingshot_places_desc),
                destination = SlingshotPredictionPlaces,
            )
        }
    }
}
