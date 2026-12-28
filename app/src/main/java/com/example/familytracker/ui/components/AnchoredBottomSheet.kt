package com.example.familytracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.familytracker.ui.theme.BottomSheetTopShape
import com.example.familytracker.ui.theme.FamMotion
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SheetDetent {
    PEEK,
    HALF,
    FULL
}

@Composable
fun ThreeDetentBottomSheet(
    detent: SheetDetent,
    onDetentChange: (SheetDetent) -> Unit,
    modifier: Modifier = Modifier,
    peekHeight: Dp = 188.dp,
    topReservedSpace: Dp = 104.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val reduceMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val ext = FamTheme.colors

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val peekPx = with(density) { peekHeight.toPx() }
        val topMinPx = with(density) { topReservedSpace.toPx() }.coerceAtMost(containerHeightPx * 0.4f)

        val fullTopPx = topMinPx
        val halfTopPx = (containerHeightPx * 0.48f).coerceIn(fullTopPx + 40f, containerHeightPx - peekPx - 40f)
        val peekTopPx = (containerHeightPx - peekPx).coerceAtLeast(halfTopPx)

        fun anchorFor(target: SheetDetent): Float = when (target) {
            SheetDetent.FULL -> fullTopPx
            SheetDetent.HALF -> halfTopPx
            SheetDetent.PEEK -> peekTopPx
        }

        val offsetY = remember { Animatable(anchorFor(detent)) }

        LaunchedEffect(detent, containerHeightPx) {
            offsetY.animateTo(
                targetValue = anchorFor(detent),
                animationSpec = FamMotion.sheetSpring(reduceMotion)
            )
        }

        val draggableState = rememberDraggableState { delta ->
            scope.launch {
                val next = (offsetY.value + delta).coerceIn(fullTopPx, peekTopPx)
                offsetY.snapTo(next)
            }
        }

        val sheetHeightDp = with(density) {
            (containerHeightPx - offsetY.value).coerceAtLeast(peekPx).toDp()
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(sheetHeightDp)
                .offset { IntOffset(0, offsetY.value.roundToInt()) }
                .shadow(
                    elevation = 16.dp,
                    shape = BottomSheetTopShape,
                    ambientColor = ext.softShadow,
                    spotColor = ext.softShadow
                )
                .clip(BottomSheetTopShape)
                .border(1.dp, ext.glassBorder, BottomSheetTopShape),
            color = MaterialTheme.colorScheme.surface,
            shape = BottomSheetTopShape
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Drag handle with 48dp accessible tap target to cycle detents
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .draggable(
                            state = draggableState,
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity ->
                                val current = offsetY.value
                                val candidates = listOf(
                                    SheetDetent.FULL to fullTopPx,
                                    SheetDetent.HALF to halfTopPx,
                                    SheetDetent.PEEK to peekTopPx
                                )
                                val projected = current + velocity * 0.11f
                                val nearest = candidates.minByOrNull { (_, px) ->
                                    abs(px - projected)
                                }?.first ?: SheetDetent.HALF

                                onDetentChange(nearest)
                                scope.launch {
                                    offsetY.animateTo(
                                        targetValue = anchorFor(nearest),
                                        animationSpec = FamMotion.sheetSpring(reduceMotion)
                                    )
                                }
                            }
                        )
                        .clickable {
                            val next = when (detent) {
                                SheetDetent.PEEK -> SheetDetent.HALF
                                SheetDetent.HALF -> SheetDetent.FULL
                                SheetDetent.FULL -> SheetDetent.PEEK
                            }
                            onDetentChange(next)
                        }
                        .semantics {
                            contentDescription = "Family members sheet handle, current size ${detent.name.lowercase()}. Tap to resize."
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    content = content
                )
            }
        }
    }
}
