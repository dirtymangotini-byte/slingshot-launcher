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

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.lawnchair.slingshot.categories.AppGroupStyle
import app.lawnchair.slingshot.categories.DrawerGroup
import app.lawnchair.slingshot.categories.GroupStore
import com.android.launcher3.R

internal enum class DragKind { APP, FOLDER }

internal data class DragPayload(val kind: DragKind, val id: String, val label: String)

@Stable
internal class DragToTabState {
    var payload by mutableStateOf<DragPayload?>(null)
    var position by mutableStateOf(Offset.Zero)
    val bounds = mutableStateMapOf<String, Rect>()

    fun start(drag: DragPayload, rootPosition: Offset) {
        bounds.clear()
        payload = drag
        position = rootPosition
    }

    fun move(rootPosition: Offset) {
        position = rootPosition
    }

    fun finish(): String? {
        val dropPosition = position
        val target = bounds.entries
            .firstOrNull { (_, rect) -> rect.contains(dropPosition) }
            ?.key
        payload = null
        bounds.clear()
        return target
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun Modifier.dragToTab(
    state: DragToTabState,
    payload: DragPayload,
    onMove: (Offset, Rect) -> Unit = { _, _ -> },
    onDropped: (String?) -> Unit,
): Modifier {
    val coords = remember { mutableStateOf<LayoutCoordinates?>(null) }
    return this
        .onGloballyPositioned { coords.value = it }
        .pointerInput(payload.kind, payload.id) {
            val rowCoords = coords.value
            detectDragGesturesAfterLongPress(
                onDragStart = { offset ->
                    val root = coords.value?.localToRoot(offset) ?: offset
                    state.start(payload, root)
                },
                onDrag = { change, _ ->
                    change.consume()
                    val root = coords.value?.localToRoot(change.position) ?: change.position
                    state.move(root)
                    val selfBounds = coords.value?.boundsInRoot()
                        ?: rowCoords?.boundsInRoot()
                        ?: Rect.Zero
                    onMove(root, selfBounds)
                },
                onDragEnd = {
                    val target = state.finish()
                    onDropped(target)
                },
                onDragCancel = {
                    state.finish()
                },
            )
        }
}

/** Floating drop palette shown while an app or folder is dragged. */
@Composable
internal fun DragDropOverlay(
    state: DragToTabState,
    groups: List<DrawerGroup>,
    modifier: Modifier = Modifier,
) {
    val payload = state.payload ?: return
    val context = LocalContext.current
    val tabs = remember(groups) { groups.filter { it.style == AppGroupStyle.TAB } }
    val folders = remember(groups) { groups.filter { it.style == AppGroupStyle.FOLDER } }
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        shape = MaterialTheme.shapes.large,
        modifier = modifier
            .statusBarsPadding()
            .fillMaxWidth()
            .padding(8.dp)
            .zIndex(10f),
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = stringResource(R.string.slingshot_groups_drop_target_title),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = stringResource(R.string.slingshot_groups_drop_hint, payload.label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (tabs.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_groups_drop_tab_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    tabs.forEach { tab ->
                        DragDropChip(
                            state = state,
                            key = "tab:${tab.id}",
                            label = GroupStore.label(context, tab),
                        )
                    }
                }
            }
            if (payload.kind == DragKind.APP && folders.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.slingshot_groups_drop_folder_section),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    folders.forEach { folder ->
                        DragDropChip(
                            state = state,
                            key = "folder:${folder.id}",
                            label = GroupStore.label(context, folder),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DragDropChip(
    state: DragToTabState,
    key: String,
    label: String,
) {
    val isTarget = state.bounds[key]?.contains(state.position) == true
    Surface(
        color = if (isTarget) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (isTarget) MaterialTheme.colorScheme.onPrimaryContainer
        else MaterialTheme.colorScheme.onSecondaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .padding(4.dp)
            .onGloballyPositioned { state.bounds[key] = it.boundsInRoot() },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        )
    }
}
