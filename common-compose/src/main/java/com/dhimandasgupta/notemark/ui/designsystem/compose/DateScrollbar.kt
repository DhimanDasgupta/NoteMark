package com.dhimandasgupta.notemark.ui.designsystem.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridLayoutInfo
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.style.styleable
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.dhimandasgupta.notemark.ui.designsystem.NoteMarkTheme
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * Scroll position indicator that shows the date of the topmost visible item next to its thumb. It
 * appears while [state] scrolls and fades out [hideDelay] after scrolling stops. It only displays
 * the position; it does not take touches.
 *
 * Place it over the grid, aligned to the end edge.
 *
 * @param isoDates ISO 8601 date of every dated item, in the order the grid shows them.
 * @param formatDate Turns one of [isoDates] into the text to show.
 * @param headerItemCount How many grid items come before the first dated one.
 */
@Composable
fun DateScrollbar(
  state: LazyStaggeredGridState,
  isoDates: ImmutableList<String>,
  formatDate: (String) -> String,
  modifier: Modifier = Modifier,
  style: Style = Style,
  headerItemCount: Int = 0,
  hideDelay: Duration = 2.seconds,
) {
  var visible by remember(state) { mutableStateOf(value = false) }
  val currentHideDelay by rememberUpdatedState(newValue = hideDelay)

  LaunchedEffect(key1 = state) {
    snapshotFlow { state.isScrollInProgress && (state.canScrollForward || state.canScrollBackward) }
      .collectLatest { scrolling ->
        // A new scroll cancels the pending hide.
        if (!scrolling) delay(duration = currentHideDelay)
        visible = scrolling
      }
  }

  // Derived, so scrolling only recomposes the label when another date reaches the top.
  val isoDate by
    remember(state, isoDates, headerItemCount) {
      derivedStateOf {
        val index = (state.firstVisibleItemIndex - headerItemCount).coerceAtLeast(minimumValue = 0)
        isoDates.getOrNull(index = index)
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
        .placeAtFraction { state.layoutInfo.scrollFraction() },
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(space = 8.dp),
    ) {
      isoDate?.let { date ->
        Text(
          text = remember(date, formatDate) { formatDate(date) },
          style = typography.bodyMedium,
          color = colorScheme.onPrimary,
          maxLines = 1,
          modifier = Modifier.styleable(null, NoteMarkTheme.styles.scrollbarLabelStyle, style),
        )
      }
      Box(modifier = Modifier.styleable(null, NoteMarkTheme.styles.scrollbarThumbStyle))
    }
  }
}

/** Places the content [fraction] of the way down. Read during placement, so it never recomposes. */
private fun Modifier.placeAtFraction(fraction: () -> Float): Modifier =
  layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0))
    layout(width = placeable.width, height = constraints.maxHeight) {
      val travel = (constraints.maxHeight - placeable.height).coerceAtLeast(minimumValue = 0)
      placeable.placeRelative(x = 0, y = (travel * fraction()).roundToInt())
    }
  }

/**
 * How far the grid is scrolled, from 0 at the top to 1 at the bottom. Item heights off screen are
 * unknown, so it compares the number of items hidden above and below, counting a partly hidden item
 * as a fraction.
 */
private fun LazyStaggeredGridLayoutInfo.scrollFraction(): Float {
  if (visibleItemsInfo.isEmpty()) return 0f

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
  return if (hidden > 0f) (hiddenAbove / hidden).coerceIn(0f, 1f) else 0f
}
