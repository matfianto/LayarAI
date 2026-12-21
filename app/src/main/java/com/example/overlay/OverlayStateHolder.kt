package com.example.overlay

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OverlayStatus(
  val isRunning: Boolean = false,
  val isBusy: Boolean = false,
  val lastMessage: String? = null,
)

object OverlayStateHolder {
  private val _state = MutableStateFlow(OverlayStatus())
  val state: StateFlow<OverlayStatus> = _state.asStateFlow()

  fun update(isRunning: Boolean, isBusy: Boolean = false, lastMessage: String? = null) {
    _state.value = OverlayStatus(isRunning = isRunning, isBusy = isBusy, lastMessage = lastMessage)
  }
}
