package com.dhimandasgupta.notemark.ui.designsystem.compose

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.window.core.layout.WindowSizeClass.Companion.HEIGHT_DP_MEDIUM_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND

// Enum to represent the different layout types
enum class DeviceLayoutType {
  PHONE_PORTRAIT,
  PHONE_LANDSCAPE,
  TABLET_LAYOUT,
}

/**
 * Determines the device layout type based on the window size class.
 *
 * @return The DeviceLayoutType (PHONE_PORTRAIT, PHONE_LANDSCAPE, or TABLET_LAYOUT).
 */
@Composable
fun getDeviceLayoutType(): DeviceLayoutType {
  val windowAdaptiveInfo = currentWindowAdaptiveInfoV2()

  return remember(key1 = windowAdaptiveInfo) {
    val windowSizeClass = windowAdaptiveInfo.windowSizeClass
    val isAtLeastMediumWidth =
      windowSizeClass.isWidthAtLeastBreakpoint(widthDpBreakpoint = WIDTH_DP_MEDIUM_LOWER_BOUND)
    val isAtLeastMediumHeight =
      windowSizeClass.isHeightAtLeastBreakpoint(heightDpBreakpoint = HEIGHT_DP_MEDIUM_LOWER_BOUND)

    when {
      !isAtLeastMediumWidth -> DeviceLayoutType.PHONE_PORTRAIT
      !isAtLeastMediumHeight -> DeviceLayoutType.PHONE_LANDSCAPE
      else -> DeviceLayoutType.TABLET_LAYOUT
    }
  }
}
