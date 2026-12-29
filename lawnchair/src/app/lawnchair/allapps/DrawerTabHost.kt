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
package app.lawnchair.allapps

/**
 * Lets the drawer tab row ask the app drawer container to change the Personal/Work page.
 * The Work tab opens the Work page. Every other tab opens the Personal page.
 */
interface DrawerTabHost {
    fun showDrawerTab(tabId: String)

    /** True when the device has work apps and the Work tab can show. */
    fun hasWorkTab(): Boolean
}
