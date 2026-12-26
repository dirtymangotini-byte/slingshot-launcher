package app.lawnchair.gestures.handlers

import android.content.Context
import app.lawnchair.LawnchairLauncher
import app.lawnchair.slingshot.integrations.messages.SlingshotMessagesActivity

/** Opens Slingshot's message centre. It shows an off or permission hint when it cannot read. */
class OpenMessageCentreGestureHandler(context: Context) : GestureHandler(context) {
    override suspend fun onTrigger(launcher: LawnchairLauncher) {
        SlingshotMessagesActivity.open(launcher)
    }
}
