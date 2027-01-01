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
package app.lawnchair.allapps

/**
 * Lets the drawer list remember the scroll position of each tab and animate a tab switch.
 * Implemented by the app drawer container.
 */
interface TabScrollHost {
    /** Returns the first visible item position and its top offset, or null when empty. */
    fun getActiveTabScroll(): IntArray?

    /** Restores a saved tab scroll position after the new tab's items are laid out. */
    fun scrollToTabPosition(position: Int, offset: Int)

    /** Short content fade so a tab switch never flashes a stale frame. */
    fun animateTabSwitch()
}
