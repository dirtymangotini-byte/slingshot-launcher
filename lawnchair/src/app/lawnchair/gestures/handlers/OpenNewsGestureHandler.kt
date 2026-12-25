package app.lawnchair.gestures.handlers

import android.content.Context
import app.lawnchair.LawnchairLauncher
import app.lawnchair.slingshot.news.SlingshotNewsActivity

/** Opens Slingshot's news panel. It does nothing with a short message when the panel is off. */
class OpenNewsGestureHandler(context: Context) : GestureHandler(context) {
    override suspend fun onTrigger(launcher: LawnchairLauncher) {
        SlingshotNewsActivity.open(launcher)
    }
}
