package dev.emsi.glances.ui.list

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.emsi.glances.fleet.FleetEntry
import dev.emsi.glances.fleet.summary

private const val HEADER_KEY = "fleet-header"
private const val FOOTER_KEY = "fleet-footer"

@Composable
internal fun FleetList(
    servers: List<FleetEntry>,
    now: Long,
    refreshing: Boolean,
    onOpen: (String) -> Unit,
    onMove: (id: String, delta: Int) -> Unit,
) {
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current

    var pendingOrder by remember { mutableStateOf<List<String>?>(null) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(0) }
    var dragOffset by remember { mutableFloatStateOf(0f) }

    val storedIds = servers.map { it.server.id }
    // Gesture callbacks outlive recomposition; read the latest order through these.
    val currentIds by rememberUpdatedState(storedIds)
    val currentOnMove by rememberUpdatedState(onMove)
    LaunchedEffect(storedIds) {
        val pending = pendingOrder
        if (draggingId == null && pending != null && (pending == storedIds || pending.toSet() != storedIds.toSet())) pendingOrder = null
    }
    val byId = servers.associateBy { it.server.id }
    val ordered = (pendingOrder ?: storedIds).mapNotNull { byId[it] }
    val summaries = ordered.map { it.summary(now) }

    fun moveDragged(id: String) {
        val info = listState.layoutInfo.visibleItemsInfo
        val dragged = info.firstOrNull { it.key == id } ?: return
        val center = dragged.offset + dragged.size / 2f + dragOffset
        val target = info.firstOrNull {
            it.key != id && it.key in currentIds && center > it.offset && center < it.offset + it.size
        } ?: return
        val order = (pendingOrder ?: currentIds).toMutableList()
        val from = order.indexOf(id)
        val to = order.indexOf(target.key as String)
        if (from < 0 || to < 0) return
        order.add(to, order.removeAt(from))
        val newTop = if (to > from) target.offset + target.size - dragged.size else target.offset
        dragOffset -= (newTop - dragged.offset)
        pendingOrder = order
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(key = HEADER_KEY) { FleetHeader(summaries, now, refreshing, onOpen) }
        items(ordered, key = { it.server.id }) { entry ->
            val id = entry.server.id
            val isDragging = draggingId == id
            val index = ordered.indexOf(entry)
            val elevation by animateFloatAsState(if (isDragging) 12f else 0f, label = "lift")
            val dragModifier = Modifier
                .zIndex(if (isDragging) 1f else 0f)
                .graphicsLayer {
                    translationY = if (isDragging) dragOffset else 0f
                    shadowElevation = elevation
                    shape = RoundedCornerShape(20.dp)
                    clip = false
                }
                .pointerInput(id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            pendingOrder = pendingOrder ?: currentIds
                            draggingId = id
                            dragStartIndex = (pendingOrder ?: currentIds).indexOf(id)
                            dragOffset = 0f
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragOffset += amount.y
                            moveDragged(id)
                        },
                        onDragEnd = {
                            val delta = (pendingOrder ?: currentIds).indexOf(id) - dragStartIndex
                            draggingId = null
                            dragOffset = 0f
                            if (delta != 0) currentOnMove(id, delta) else pendingOrder = null
                        },
                        onDragCancel = {
                            draggingId = null
                            dragOffset = 0f
                            pendingOrder = null
                        },
                    )
                }
                .semantics {
                    customActions = buildList {
                        if (index > 0) add(CustomAccessibilityAction("Move up") { onMove(id, -1); true })
                        if (index < ordered.lastIndex) add(CustomAccessibilityAction("Move down") { onMove(id, 1); true })
                    }
                }
            ServerCard(
                entry = entry,
                summary = summaries[index],
                now = now,
                onClick = { onOpen(id) },
                modifier = (if (isDragging) Modifier else Modifier.animateItem()).then(dragModifier),
            )
        }
        if (ordered.size > 1) {
            item(key = FOOTER_KEY) {
                Text(
                    "Long-press a server to reorder. The widgets follow this order.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 4.dp),
                )
            }
        }
    }
}
