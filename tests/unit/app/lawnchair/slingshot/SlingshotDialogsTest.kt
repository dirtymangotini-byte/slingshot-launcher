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
package app.lawnchair.slingshot

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Covers the dialog theme guard that prevents the 2.0.9 icon group picker crash
 * (`Resources$NotFoundException Resource ID #0x0` from a context with no alert dialog theme).
 */
class SlingshotDialogsTest {

    @Test
    fun `a theme without alertDialogTheme fails before a dialog is built`() {
        try {
            SlingshotDialogs.requireDialogAttributes(alertDialogTheme = 0, alertDialogStyle = 0x7f120001)
            fail("Expected missing alertDialogTheme to throw")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("alertDialogTheme"))
        }
    }

    @Test
    fun `a theme without alertDialogStyle fails before a dialog is built`() {
        try {
            SlingshotDialogs.requireDialogAttributes(alertDialogTheme = 0x7f130001, alertDialogStyle = 0)
            fail("Expected missing alertDialogStyle to throw")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("alertDialogStyle"))
        }
    }

    @Test
    fun `a complete dialog theme passes the guard`() {
        SlingshotDialogs.requireDialogAttributes(0x7f130001, 0x7f120001)
    }

    @Test
    fun `the Slingshot dialog theme defines the AppCompat dialog attributes`() {
        val styles = File("lawnchair/res/values/styles.xml").readText()
        val block = styles.substringAfter("<style name=\"SlingshotDialogTheme\"")
            .substringBefore("</style>")
        assertTrue(block.contains("parent=\"Theme.AppCompat.Dialog.Alert\""))
        assertTrue(block.contains("name=\"alertDialogTheme\""))
        assertTrue(block.contains("name=\"alertDialogStyle\""))
    }

    @Test
    fun `every Slingshot AlertDialog Builder uses the themed helper`() {
        val roots = listOf(
            File("lawnchair/src/app/lawnchair/slingshot"),
            File("lawnchair/src/app/lawnchair/ui/popup/LawnchairShortcut.kt"),
        )
        val files = roots.flatMap { root ->
            if (root.isDirectory) {
                root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
            } else {
                listOf(root)
            }
        }
        var checked = 0
        for (file in files) {
            val source = file.readText()
            if (file.name == "SlingshotDialogs.kt") continue
            val rawBuilder = Regex("""AlertDialog\.Builder\s*\(""").findAll(source).count()
            val helperBuilder = Regex("""SlingshotDialogs\.builder\s*\(""").findAll(source).count()
            if (rawBuilder > 0) {
                throw AssertionError("${file.name} still calls AlertDialog.Builder(...) directly; use SlingshotDialogs.builder")
            }
            checked += helperBuilder
        }
        // Picker, icon group actions, icon group view, icon group editor, stack actions, stack editor.
        assertTrue("Expected at least 6 Slingshot dialogs using the helper, found $checked", checked >= 6)
    }

    @Test
    fun `the icon group picker uses the themed builder`() {
        val picker = File("lawnchair/src/app/lawnchair/slingshot/home/IconGroupPicker.kt").readText()
        assertTrue(picker.contains("SlingshotDialogs.builder(launcher)"))
        assertFalse(picker.contains("AlertDialog.Builder("))
    }
}
