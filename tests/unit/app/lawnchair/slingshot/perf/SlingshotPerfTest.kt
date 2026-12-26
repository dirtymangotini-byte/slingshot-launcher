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
package app.lawnchair.slingshot.perf

import org.junit.Assert.assertEquals
import org.junit.Test

class SlingshotPerfTest {

    @Test
    fun `missing timing is shown as a dash`() {
        assertEquals("-", SlingshotPerf.formatLastResume(SlingshotPerf.LastResume(-1L, cold = false)))
    }

    @Test
    fun `resume timing is shown in milliseconds`() {
        assertEquals("842 ms", SlingshotPerf.formatLastResume(SlingshotPerf.LastResume(842L, cold = true)))
        assertEquals("0 ms", SlingshotPerf.formatLastResume(SlingshotPerf.LastResume(0L, cold = false)))
    }

    @Test
    fun `perf mode trims transition duration to zero`() {
        assertEquals(0, PerfMode.transitionDuration(300, perfModeEnabled = true))
        assertEquals(300, PerfMode.transitionDuration(300, perfModeEnabled = false))
        assertEquals(0, PerfMode.transitionDuration(0, perfModeEnabled = false))
    }

    @Test
    fun `fixture has more than three hundred apps and stable labels`() {
        assertEquals(320, SlingshotDebugReceiver.FIXTURE_COUNT)
        assertEquals(320, SlingshotDebugReceiver.FIXTURE_COUNT)
        assertEquals("com.slingshot.perf.fixture", SlingshotDebugReceiver.FIXTURE_PACKAGE)
    }
}
