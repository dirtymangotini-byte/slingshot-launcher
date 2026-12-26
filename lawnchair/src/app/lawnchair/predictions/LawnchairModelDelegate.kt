package app.lawnchair.predictions

import android.content.Context
import androidx.annotation.WorkerThread
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.dagger.ApplicationContext
import com.android.launcher3.model.PredictedItemFactory
import com.android.launcher3.model.QuickstepModelDelegate
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.PredictedContainerInfo
import com.android.launcher3.pm.UserCache
import com.android.launcher3.util.IntSparseArrayMap
import javax.inject.Inject
import javax.inject.Named

/**
 * 2.0.23: the old Lawnchair/AOSP prediction path is removed. Most used and predicted apps now
 * come from one source, [app.lawnchair.usage.UsageStore]. This delegate never asks a predictor
 * for apps and never loads old saved suggestions.
 */
@Suppress("VisibleForTests")
class LawnchairModelDelegate @Inject constructor(
    @ApplicationContext context: Context,
    idp: InvariantDeviceProfile,
    userCache: UserCache,
    itemParserFactory: PredictedItemFactory.Factory,
    @Named("ICONS_DB") dbFileName: String?,
) : QuickstepModelDelegate(context, idp, userCache, itemParserFactory, dbFileName) {

    /** No old saved hotseat, drawer or widget suggestions are loaded into the model. */
    override fun loadAndAddExtraModelItems(outLoadedItems: IntSparseArrayMap<ItemInfo>) {
        outLoadedItems.put(
            mHotseatPredictionState.containerId,
            PredictedContainerInfo(mHotseatPredictionState.containerId, emptyList()),
        )
        outLoadedItems.put(
            mAllPredictionAppsState.containerId,
            PredictedContainerInfo(mAllPredictionAppsState.containerId, emptyList()),
        )
        outLoadedItems.put(
            mWidgetsRecommendationState.containerId,
            PredictedContainerInfo(mWidgetsRecommendationState.containerId, emptyList()),
        )
    }

    @WorkerThread
    override fun recreatePredictors() {
        clearPredictions()
    }

    @WorkerThread
    override fun workspaceLoadComplete() {
        super.workspaceLoadComplete()
        clearPredictions()
    }

    @WorkerThread
    override fun modelLoadComplete() {
        super.modelLoadComplete()
        clearPredictions()
    }

    @WorkerThread
    override fun validateData() {
        super.validateData()
        clearPredictions()
    }

    @WorkerThread
    override fun destroy() {
        clearPredictions()
        super.destroy()
    }

    private fun clearPredictions() {
        mAllPredictionAppsState.destroyPredictor()
        mHotseatPredictionState.destroyPredictor()
        mWidgetsRecommendationState.destroyPredictor()
    }
}
