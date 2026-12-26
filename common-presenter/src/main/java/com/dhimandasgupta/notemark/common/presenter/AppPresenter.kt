package com.dhimandasgupta.notemark.common.presenter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dhimandasgupta.notemark.common.state.AppAction
import com.dhimandasgupta.notemark.common.state.AppState
import com.dhimandasgupta.notemark.common.state.impl.AppStateMachineFactory
import com.dhimandasgupta.notemark.common.state.impl.AppStateStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AppPresenter(private val appStateStore: AppStateStore) {
  private val actions = MutableSharedFlow<AppAction>(extraBufferCapacity = 10)

  @Composable
  fun uiModel(): AppState {
    var applicationState: AppState by
      remember(key1 = Unit) { mutableStateOf(value = AppStateMachineFactory.defaultAppState) }

    // Receives the State from the StateMachine
    LaunchedEffect(key1 = Unit) {
      launch {
        // Not on another dispatcher: writing Compose state there can deadlock with a recomposition
        appStateStore.state.collectLatest { appState ->
          applicationState = appState
        }
      }

      // Send the Events to the State Machine through Actions
      launch {
        actions.collect { event ->
          appStateStore.dispatch(action = event)
        }
      }
    }

    return applicationState
  }

  fun dispatchAction(action: AppAction) {
    actions.tryEmit(value = action)
  }
}
