package com.dhimandasgupta.notemark.ui.designsystem.compose

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridLayoutInfo
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.style.styleable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.dhimandasgupta.notemark.common.compose.R
import com.dhimandasgupta.notemark.ui.designsystem.NoteMarkTheme
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Scroll position indicator that shows a date next to its thumb: the first date at the top of the
 * grid, the last one at the bottom, and the date at the matching position in between. It appears
 * while [state] scrolls and fades out [hideDelay] after scrolling stops. Holding it and dragging
 * vertically scrolls the grid; the arrows around the date hint at that.
 *
 * Place it over the grid, aligned to the end edge.
 *
 * @param isoDates ISO 8601 date of every dated item, in the order the grid shows them.
 * @param formatDate Turns one of [isoDates] into the text to show.
 */
@Composable
fun DateScrollbar(
  state: LazyStaggeredGridState,
  isoDates: ImmutableList<String>,
  formatDate: (String) -> String,
  modifier: Modifier = Modifier,
  style: Style = Style,
  hideDelay: Duration = 2.seconds,
) {
  var visible by remember(state) { mutableStateOf(value = false) }
  // Where the finger holds the thumb, or null when it is not held. It can go past 0..1, so the
  // thumb
  // stays under a finger that overshoots and comes back.
  var dragFraction by remember(state) { mutableStateOf<Float?>(value = null) }
  var travel by remember { mutableIntStateOf(value = 0) }
  val currentHideDelay by rememberUpdatedState(newValue = hideDelay)

  LaunchedEffect(key1 = state) {
    snapshotFlow {
        dragFraction != null ||
          (state.isScrollInProgress && (state.canScrollForward || state.canScrollBackward))
      }
      .collectLatest { scrolling ->
        // A new scroll cancels the pending hide.
        if (!scrolling) delay(duration = currentHideDelay)
        visible = scrolling
      }
  }

  val draggableState = rememberDraggableState { delta ->
    if (travel > 0) {
      val extent = state.layoutInfo.scrollExtent()
      val target = (dragFraction ?: extent.fraction) + delta / travel
      dragFraction = target
      // Measured from the actual position, so each movement corrects earlier estimation errors.
      state.dispatchRawDelta((target.coerceIn(0f, 1f) - extent.fraction) * extent.rangePx)
    }
  }

  // Derived, so scrolling only recomposes the label when the date changes.
  val isoDate by
    remember(state, isoDates) {
      derivedStateOf {
        // The topmost item would never get to the last dates, which stay lower on the screen.
        val fraction = state.layoutInfo.scrollExtent().fraction
        isoDates.getOrNull(index = (fraction * isoDates.lastIndex).roundToInt())
      }
    }

  if (isoDate == null) return

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn() + scaleIn(),
    exit = fadeOut() + scaleOut(),
    modifier =
      modifier
        // The notes already announce their dates.
        .clearAndSetSemantics {}
        .fillMaxHeight()
        .placeAtFraction(onTravelChanged = { travel = it }) {
          dragFraction?.coerceIn(0f, 1f) ?: state.layoutInfo.scrollExtent().fraction
        },
  ) {
    // Releases the thumb if it leaves the screen while held.
    DisposableEffect(key1 = state) { onDispose { dragFraction = null } }

    Row(
      modifier =
        Modifier.draggable(
          state = draggableState,
          orientation = Orientation.Vertical,
          startDragImmediately = true,
          onDragStarted = {
            dragFraction = state.layoutInfo.scrollExtent().fraction
            // Stops a running fling, which would fight the drag.
            state.stopScroll(scrollPriority = MutatePriority.UserInput)
          },
          onDragStopped = { dragFraction = null },
        ),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
    ) {
      isoDate?.let { date ->
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.styleable(null, NoteMarkTheme.styles.scrollbarLabelStyle, style),
        ) {
          ScrollbarArrow(icon = R.drawable.ic_arrow_up)
          Text(
            text = remember(date, formatDate) { formatDate(date) },
            style = typography.bodyMedium,
            color = colorScheme.onPrimary,
            maxLines = 1,
          )
          ScrollbarArrow(icon = R.drawable.ic_arrow_down)
        }
      }
      Box(modifier = Modifier.styleable(null, NoteMarkTheme.styles.scrollbarThumbStyle))
    }
  }
}

@Composable
private fun ScrollbarArrow(@DrawableRes icon: Int) {
  Icon(
    painter = painterResource(id = icon),
    contentDescription = null,
    tint = colorScheme.onPrimary,
    modifier = Modifier.size(size = 16.dp),
  )
}

/**
 * Places the content [fraction] of the way down. Read during placement, so it never recomposes.
 * [onTravelChanged] receives how many pixels the content can move.
 */
private fun Modifier.placeAtFraction(
  onTravelChanged: (Int) -> Unit,
  fraction: () -> Float,
): Modifier = layout { measurable, constraints ->
  val placeable = measurable.measure(constraints.copy(minHeight = 0))
  val travel = (constraints.maxHeight - placeable.height).coerceAtLeast(minimumValue = 0)
  onTravelChanged(travel)
  layout(width = placeable.width, height = constraints.maxHeight) {
    placeable.placeRelative(x = 0, y = (travel * fraction()).roundToInt())
  }
}

/** Scroll position from 0 to 1, and the estimated pixels between the two ends. */
private class ScrollExtent(val fraction: Float, val rangePx: Float)

/**
 * How far the grid is scrolled, from 0 at the top to 1 at the bottom. Item heights off screen are
 * unknown, so it compares the number of items hidden above and below, counting a partly hidden item
 * as a fraction.
 */
private fun LazyStaggeredGridLayoutInfo.scrollExtent(): ScrollExtent {
  if (visibleItemsInfo.isEmpty()) return ScrollExtent(fraction = 0f, rangePx = 0f)

  var hiddenAbove = 0f
  var hiddenBelow = 0f
  var lastIndex = 0
  visibleItemsInfo.forEach { item ->
    lastIndex = maxOf(lastIndex, item.index)
    val height = item.size.height.coerceAtLeast(minimumValue = 1).toFloat()
    val top = item.offset.y
    hiddenAbove += ((viewportStartOffset - top) / height).coerceIn(0f, 1f)
    hiddenBelow += ((top + height - viewportEndOffset) / height).coerceIn(0f, 1f)
  }
  // Items fill the shortest lane in order, so anything before the last visible one that is not on
  // screen has already scrolled off the top.
  hiddenAbove += lastIndex + 1 - visibleItemsInfo.size
  hiddenBelow += totalItemsCount - 1 - lastIndex

  val hidden = hiddenAbove + hiddenBelow
  if (hidden <= 0f) return ScrollExtent(fraction = 0f, rangePx = 0f)

  // Assumes hidden items are packed as densely as the visible ones, which accounts for lanes and
  // spacing.
  val shown = (totalItemsCount - hidden).coerceAtLeast(minimumValue = 1f)
  val pxPerItem = (viewportEndOffset - viewportStartOffset) / shown
  return ScrollExtent(
    fraction = (hiddenAbove / hidden).coerceIn(0f, 1f),
    rangePx = hidden * pxPerItem,
  )
}
