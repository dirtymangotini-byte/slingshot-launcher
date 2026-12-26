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
package app.lawnchair.slingshot.effects

import android.view.View
import android.view.ViewGroup
import app.lawnchair.slingshot.perf.PerfMode

/**
 * Applies the selected home page effect and app drawer scroll effect to the launcher views.
 * Called from PagedView (home pages) and AllAppsRecyclerView (vertical app drawer).
 *
 * Only scale, alpha, rotation and vertical translation are used. Horizontal translation is left
 * alone because PagedView uses it for its own page wrap.
 */
object SlingshotEffectHooks {

    /** Applies the home page effect to every page of a PagedView, from its current scroll. */
    @JvmStatic
    fun applyHomeEffect(pagedView: ViewGroup) {
        val context = pagedView.context ?: return
        val effect = if (PerfMode.isEnabled(context)) SlingshotEffects.SIMPLE else SlingshotEffectPrefs.homeEffect(context)
        val width = pagedView.width
        if (width <= 0) return
        val centre = pagedView.scrollX + width / 2f
        val count = pagedView.childCount
        for (i in 0 until count) {
            val child = pagedView.getChildAt(i) ?: continue
            val childWidth = child.width
            if (childWidth <= 0) continue
            val childCentre = child.left + childWidth / 2f
            val progress = ((childCentre - centre) / childWidth).coerceIn(-1f, 1f)
            applyTransform(child, SlingshotEffects.homeTransform(effect, progress), child.height.toFloat())
        }
    }

    /** Applies the app drawer scroll effect to every visible row of the drawer list. */
    @JvmStatic
    fun applyDrawerEffect(recyclerView: ViewGroup) {
        val context = recyclerView.context ?: return
        val effect = if (PerfMode.isEnabled(context)) SlingshotEffects.SIMPLE else SlingshotEffectPrefs.drawerEffect(context)
        val height = recyclerView.height - recyclerView.paddingTop - recyclerView.paddingBottom
        if (height <= 0) return
        val centre = recyclerView.paddingTop + height / 2f
        val halfHeight = height / 2f
        val count = recyclerView.childCount
        for (i in 0 until count) {
            val child = recyclerView.getChildAt(i) ?: continue
            val childCentre = (child.top + child.bottom) / 2f
            val offset = ((childCentre - centre) / halfHeight).coerceIn(-1f, 1f)
            applyTransform(child, SlingshotEffects.drawerTransform(effect, offset), child.height.toFloat())
        }
    }

    private fun applyTransform(view: View, transform: EffectTransform, height: Float) {
        if (transform.isIdentity) {
            reset(view)
            return
        }
        view.scaleX = transform.scaleX
        view.scaleY = transform.scaleY
        view.translationY = transform.translationY * height
        view.rotationX = transform.rotationX
        view.rotationY = transform.rotationY
        view.alpha = transform.alpha
    }

    private fun reset(view: View) {
        if (view.scaleX != 1f) view.scaleX = 1f
        if (view.scaleY != 1f) view.scaleY = 1f
        if (view.translationY != 0f) view.translationY = 0f
        if (view.rotationX != 0f) view.rotationX = 0f
        if (view.rotationY != 0f) view.rotationY = 0f
        if (view.alpha != 1f) view.alpha = 1f
    }
}
