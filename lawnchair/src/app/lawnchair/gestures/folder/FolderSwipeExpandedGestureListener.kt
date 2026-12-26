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
package app.lawnchair.gestures.folder

import app.lawnchair.gestures.AnimatedDirectionalGestureListener
import app.lawnchair.gestures.type.GestureType
import com.android.launcher3.folder.FolderIcon

/**
 * 2.0.13: swipe up on a folder icon opens the folder as a full-screen grid when the
 * "Swipe up on a folder" setting is on. A normal tap still opens the small popup.
 */
class FolderSwipeExpandedGestureListener(
    private val folderIcon: FolderIcon,
) : AnimatedDirectionalGestureListener(folderIcon) {

    override fun onSwipeTop(velocity: Float): Boolean {
        val folder = folderIcon.folder ?: return false
        if (folder.isOpen || folder.isDestroyed) return false
        folderIcon.cancelLongPress()
        animateSwipe(GestureType.SWIPE_UP, velocity)
        folder.openExpanded()
        return true
    }

    override fun onSwipeDown(velocity: Float) = false
    override fun onSwipeLeft(velocity: Float) = false
    override fun onSwipeRight(velocity: Float) = false

    override fun shouldTranslate(gestureType: GestureType, diff: Float): Boolean {
        return gestureType == GestureType.SWIPE_UP
    }
}
