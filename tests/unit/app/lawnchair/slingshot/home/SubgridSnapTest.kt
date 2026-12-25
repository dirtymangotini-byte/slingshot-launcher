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

import org.junit.Assert.assertEquals
import org.junit.Test

class SubgridSnapTest {

    @Test
    fun `first half of a cell stays on the cell edge`() {
        assertEquals(0, SubgridSnap.offset(0.0f, cellIndex = 1, span = 1, gridSize = 5))
        assertEquals(0, SubgridSnap.offset(0.49f, cellIndex = 1, span = 1, gridSize = 5))
    }

    @Test
    fun `second half of a cell snaps to the half-cell offset`() {
        assertEquals(1, SubgridSnap.offset(0.5f, cellIndex = 1, span = 1, gridSize = 5))
        assertEquals(1, SubgridSnap.offset(0.99f, cellIndex = 1, span = 1, gridSize = 5))
    }

    @Test
    fun `edge of the grid has no room for an offset`() {
        // A 1-wide item in the last column cannot move right.
        assertEquals(0, SubgridSnap.offset(0.9f, cellIndex = 4, span = 1, gridSize = 5))
        // A 2-wide widget that reaches the last column cannot move right either.
        assertEquals(0, SubgridSnap.offset(0.9f, cellIndex = 3, span = 2, gridSize = 5))
        // One cell earlier has room.
        assertEquals(1, SubgridSnap.offset(0.9f, cellIndex = 2, span = 2, gridSize = 5))
    }

    @Test
    fun `pixel offset uses the drop centre inside the cell`() {
        // Cell starts at 100 and is 200 wide: centre 150 is in the first half, 250 in the second.
        assertEquals(0, SubgridSnap.offsetAt(150f, 100f, 200f, cellIndex = 0, span = 1, gridSize = 4))
        assertEquals(1, SubgridSnap.offsetAt(250f, 100f, 200f, cellIndex = 0, span = 1, gridSize = 4))
        // A drop before the cell start clamps to the edge.
        assertEquals(0, SubgridSnap.offsetAt(50f, 100f, 200f, cellIndex = 0, span = 1, gridSize = 4))
    }

    @Test
    fun `zero cell size or grid size gives no offset`() {
        assertEquals(0, SubgridSnap.offsetAt(150f, 100f, 0f, cellIndex = 0, span = 1, gridSize = 4))
        assertEquals(0, SubgridSnap.offset(0.9f, cellIndex = 0, span = 1, gridSize = 0))
    }
}
