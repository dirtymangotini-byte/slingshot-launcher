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
package app.lawnchair.slingshot.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Old deep link from 2.0.42: categories are groups now and open in Organise drawer. */
@Composable
fun SlingshotCategoriesPreference(modifier: Modifier = Modifier) {
    SlingshotOrganiseDrawerPreference(modifier)
}
