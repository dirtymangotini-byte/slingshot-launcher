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
package app.lawnchair.slingshot.update

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Delivers update download progress on the main dispatcher. The download loop runs on an IO
 * thread, so the callback must never write Compose state directly from that thread.
 */
object UpdateProgress {
    suspend fun deliver(
        onProgress: (Int) -> Unit,
        percent: Int,
        dispatcher: CoroutineDispatcher = Dispatchers.Main,
    ) {
        withContext(dispatcher) {
            onProgress(percent.coerceIn(0, 100))
        }
    }

    /** Percent for a byte count, or null when the total size is unknown. */
    fun percent(copied: Long, total: Long): Int? {
        if (total <= 0L) return null
        return ((copied.coerceAtLeast(0L) * 100L) / total).toInt().coerceIn(0, 100)
    }
}
