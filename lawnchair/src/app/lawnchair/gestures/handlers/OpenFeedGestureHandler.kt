package app.lawnchair.gestures.handlers

import android.content.Context
import app.lawnchair.LawnchairLauncher

/**
 * The old feed (-1 screen) is no longer shown, because News is its own panel page.
 * The handler stays so existing gesture choices do not break, and it does nothing.
 */
class OpenFeedGestureHandler(context: Context) : GestureHandler(context) {

    override suspend fun onTrigger(launcher: LawnchairLauncher) = Unit
}
