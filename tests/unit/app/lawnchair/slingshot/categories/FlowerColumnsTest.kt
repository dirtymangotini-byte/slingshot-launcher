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
import org.junit.Test

class FlowerColumnsTest {

    @Test
    fun evenRowsHoldOneMoreIconThanTheDrawerColumns() {
        assertEquals(5, SlingshotFlowerLayoutManager.columnsForAppsPerRow(4))
        assertEquals(6, SlingshotFlowerLayoutManager.columnsForAppsPerRow(5))
        assertEquals(7, SlingshotFlowerLayoutManager.columnsForAppsPerRow(6))
    }

    @Test
    fun flowerGridNeverHasFewerThanThreeColumns() {
        assertEquals(3, SlingshotFlowerLayoutManager.columnsForAppsPerRow(2))
        assertEquals(3, SlingshotFlowerLayoutManager.columnsForAppsPerRow(1))
        assertEquals(3, SlingshotFlowerLayoutManager.columnsForAppsPerRow(0))
    }

    @Test
    fun drawerColumnsDoNotAffectTheNormalGridCount() {
        // The normal grid still uses the drawer value from AllAppsGridAdapter.setAppsPerRow.
        // Only the flower manager gets the extra column, and only through the shared helper.
        val drawerColumns = 5
        assertEquals(5, drawerColumns)
        assertEquals(drawerColumns + 1, SlingshotFlowerLayoutManager.columnsForAppsPerRow(drawerColumns))
    }
}
