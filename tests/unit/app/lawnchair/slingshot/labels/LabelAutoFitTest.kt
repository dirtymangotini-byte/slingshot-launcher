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
package app.lawnchair.slingshot.labels

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelAutoFitTest {

    private fun text(path: String) = File(path).readText()

    @Test
    fun `two line labels are on by default and cover drawers folders and home`() {
        val config = text("lawnchair/res/values/config.xml")
        assertTrue(config.contains("<bool name=\"config_default_enable_two_line_allapps\">true</bool>"))
        val bubble = text("src/com/android/launcher3/BubbleTextView.java")
        val start = bubble.indexOf("protected boolean shouldUseTwoLine()")
        assertTrue(start >= 0)
        val body = bubble.substring(start, bubble.indexOf("}", start) + 1)
        assertTrue("Every label type uses the full-name layout", body.contains("return true;"))
        assertFalse(body.contains("enableTwoLinesInAllApps"))
        assertFalse(body.contains("maxFolderChildTextLineCount >= 2"))
    }

    @Test
    fun `labels wrap at words and shrink until the full name fits`() {
        val bubble = text("src/com/android/launcher3/BubbleTextView.java")
        listOf(
            "modifyTitleToSupportMultiLine(",
            "private static boolean labelFits(",
            "private float mLabelBaseTextSize = 0f;",
            "for (int step = 0; step <= steps; step++)",
            "float factor = 1f - 0.05f * step; // 100% down to 50%",
            "if (labelFits(candidate, paint, availableWidth, allowedVerticalSpace)) {",
            "setTextSize(TypedValue.COMPLEX_UNIT_PX, chosenSize)",
            "setMaxLines(2)",
            "layout.getLineCount() > 2",
            "layout.getLineWidth(line) > width + 0.5f",
        ).forEach { piece -> assertTrue("Missing label auto-fit piece $piece", bubble.contains(piece)) }
        // The view bounds are not changed, so the icon grid stays aligned.
        assertFalse(bubble.contains("setLayoutParams("))
    }
}
