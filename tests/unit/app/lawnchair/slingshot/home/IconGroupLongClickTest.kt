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
package app.lawnchair.slingshot.home

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IconGroupLongClickTest {

    @Test
    fun `tile long click never calls performLongClick on the view that owns the listener`() {
        val source = File("lawnchair/src/app/lawnchair/slingshot/home/IconGroupView.kt").readText()
        // Old bug: setOnLongClickListener { performLongClick(); true } recursed until the stack
        // overflowed. No long-click listener in this file may invoke performLongClick on itself.
        val selfRecursive = Regex(
            "setOnLongClickListener\\s*\\{[^}]*?\\bperformLongClick\\s*\\(",
            RegexOption.DOT_MATCHES_ALL,
        )
        assertFalse(
            "IconGroupView has a self-invoking long-click listener",
            selfRecursive.containsMatchIn(source),
        )
        // The tile handler asks the group (the parent that owns the workspace listener) once.
        assertTrue(source.contains("private fun handleTileLongClick(): Boolean"))
        assertTrue(source.contains("this@IconGroupView.performLongClick()"))
        // All three editable tile kinds use the shared handler.
        assertTrue(
            "App, missing and more tiles must all use handleTileLongClick",
            Regex("setOnLongClickListener \\{ handleTileLongClick\\(\\) \\}").findAll(source).count() == 3,
        )
        // No unqualified self-call remains anywhere in the file.
        val unqualified = Regex("(?<!this@IconGroupView\\.)\\bperformLongClick\\s*\\(")
        assertFalse(
            "Found a performLongClick call that is not on the group view",
            unqualified.containsMatchIn(source),
        )
    }

    @Test
    fun `workspace long click still routes a group to the editor or drag flow once`() {
        val actions = File("lawnchair/src/app/lawnchair/slingshot/home/IconGroupActions.kt").readText()
        assertTrue(actions.contains("fun onGroupLongClick"))
        assertTrue(actions.contains("IconGroupEditor.show(launcher, groupView)"))
        assertTrue(actions.contains("ItemLongClickListener.beginDrag"))
        val touch = File("src/com/android/launcher3/touch/ItemLongClickListener.java").readText()
        assertTrue(touch.contains("IconGroupActions.INSTANCE"))
        assertTrue(touch.contains(".onGroupLongClick(v, launcher)"))
    }
}
