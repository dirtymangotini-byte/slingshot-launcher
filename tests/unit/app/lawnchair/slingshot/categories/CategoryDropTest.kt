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
package app.lawnchair.slingshot.categories

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryDropTest {

    private val tabs = listOf(
        CategoryDropRect(AppCategories.ALL, 0, 0, 100, 50),
        CategoryDropRect(AppCategories.COMMUNICATION, 100, 0, 200, 50),
        CategoryDropRect(AppCategories.GAMES, 200, 0, 300, 50),
        CategoryDropRect(AppCategories.MEDIA, 0, 200, 400, 250),
    )

    @Test
    fun `finds the category tab or header under the drop point`() {
        assertEquals(AppCategories.COMMUNICATION, CategoryDrop.targetAt(120, 20, tabs))
        assertEquals(AppCategories.GAMES, CategoryDrop.targetAt(250, 40, tabs))
        assertEquals(AppCategories.MEDIA, CategoryDrop.targetAt(10, 220, tabs))
    }

    @Test
    fun `all apps tab and empty space are not drop targets`() {
        assertNull(CategoryDrop.targetAt(10, 20, tabs))
        assertNull(CategoryDrop.targetAt(500, 500, tabs))
    }

    @Test
    fun `right and bottom edges are outside the target`() {
        assertNull(CategoryDrop.targetAt(300, 20, tabs))
        assertNull(CategoryDrop.targetAt(150, 50, tabs))
        assertNull(CategoryDrop.targetAt(99, 50, tabs))
    }

    @Test
    fun `smallest overlapping target wins`() {
        val nested = tabs + CategoryDropRect(AppCategories.WORK, 110, 5, 150, 40)
        assertEquals(AppCategories.WORK, CategoryDrop.targetAt(120, 20, nested))
        assertEquals(AppCategories.COMMUNICATION, CategoryDrop.targetAt(180, 20, nested))
    }

    @Test
    fun `only a real app and a real category can be a drop`() {
        assertTrue(CategoryDrop.canDrop("com.whatsapp/.Main", AppCategories.COMMUNICATION))
        assertTrue(CategoryDrop.canDrop("com.whatsapp/.Main", "user:family"))
        assertFalse(CategoryDrop.canDrop(null, AppCategories.GAMES))
        assertFalse(CategoryDrop.canDrop("", AppCategories.GAMES))
        assertFalse(CategoryDrop.canDrop("com.whatsapp/.Main", null))
        assertFalse(CategoryDrop.canDrop("com.whatsapp/.Main", AppCategories.ALL))
    }
}
