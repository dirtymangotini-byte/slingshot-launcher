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
package app.lawnchair.slingshot.news

/**
 * How the news panel opens. The key is saved in the news settings file on the phone and is a
 * plain string, so an older build ignores it and a newer build falls back to the default.
 */
enum class NewsOpenGesture(val key: String) {
    /** Swipe left on the last home page (the original way, fixed in 2.0.16). */
    LAST_PAGE_SWIPE("last_page_swipe"),

    /** Swipe right on the first home page (the mirror of the last-page swipe, 2.0.18). */
    FIRST_PAGE_SWIPE("first_page_swipe"),

    /** Swipe in from the left screen edge. */
    LEFT_EDGE_SWIPE("left_edge_swipe"),

    /** Swipe up on an empty part of the home screen. */
    SWIPE_UP_HOME("swipe_up_home"),

    /** Swipe down on an empty part of the home screen. */
    SWIPE_DOWN_HOME("swipe_down_home"),

    /** Double tap an empty part of the home screen. */
    DOUBLE_TAP_HOME("double_tap_home"),

    /** Long press an empty part of the home screen. */
    LONG_PRESS_HOME("long_press_home");

    companion object {
        val DEFAULT = LAST_PAGE_SWIPE

        fun fromKey(raw: String?): NewsOpenGesture =
            entries.firstOrNull { it.key == raw } ?: DEFAULT

        fun isHomeSwipe(gesture: NewsOpenGesture?): Boolean =
            gesture == SWIPE_UP_HOME || gesture == SWIPE_DOWN_HOME
    }
}
