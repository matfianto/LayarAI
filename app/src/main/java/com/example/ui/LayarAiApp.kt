package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.screens.GlossaryScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import kotlinx.coroutines.launch

enum class AppDestination(
  val route: String,
  val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  HOME("home", R.string.nav_home, Icons.Filled.Translate, Icons.Outlined.Translate),
  HISTORY("history", R.string.nav_history, Icons.Filled.History, Icons.Outlined.History),
  GLOSSARY("glossary", R.string.nav_glossary, Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder),
  SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
}

@Composable
fun LayarAiApp(
  factory: LayarViewModelFactory,
  hasOverlayPermission: Boolean,
  incomingGlossaryPair: Pair<String, String>?,
  onConsumeIncomingGlossary: () -> Unit,
  onRequestOverlayPermission: () -> Unit,
  onStartOverlay: () -> Unit,
  onStopOverlay: () -> Unit,
  onPickImage: () -> Unit,
  homeViewModel: HomeTranslatorViewModel = viewModel(factory = factory),
  historyViewModel: HistoryViewModel = viewModel(factory = factory),
  glossaryViewModel: GlossaryViewModel = viewModel(factory = factory),
  settingsViewModel: SettingsViewModel = viewModel(factory = factory),
) {
  var currentDestination by remember { mutableStateOf(AppDestination.HOME) }
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  val showMessage: (String) -> Unit = { msg ->
    scope.launch {
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(msg)
    }
  }

  LaunchedEffect(incomingGlossaryPair) {
    if (incomingGlossaryPair != null) {
      currentDestination = AppDestination.GLOSSARY
    }
  }

  if (currentDestination != AppDestination.HOME) {
    BackHandler { currentDestination = AppDestination.HOME }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 720.dp

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = MaterialTheme.colorScheme.background,
      contentWindowInsets = WindowInsets.safeDrawing,
      snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
      bottomBar = {
        if (!useRail) {
          NavigationBar(windowInsets = WindowInsets.navigationBars) {
            AppDestination.entries.forEach { dest ->
              val selected = dest == currentDestination
              NavigationBarItem(
                selected = selected,
                onClick = { currentDestination = dest },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes),
                  )
                },
                label = { Text(stringResource(dest.labelRes)) },
                modifier = Modifier.testTag("nav_${dest.route}"),
              )
            }
          }
        }
      },
    ) { innerPadding ->
      Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
        if (useRail) {
          NavigationRail(
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
          ) {
            AppDestination.entries.forEach { dest ->
              val selected = dest == currentDestination
              NavigationRailItem(
                selected = selected,
                onClick = { currentDestination = dest },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = stringResource(dest.labelRes),
                  )
                },
                label = { Text(stringResource(dest.labelRes)) },
                modifier = Modifier.testTag("rail_${dest.route}"),
              )
            }
          }
        }

        when (currentDestination) {
          AppDestination.HOME ->
            HomeScreen(
              viewModel = homeViewModel,
              hasOverlayPermission = hasOverlayPermission,
              onRequestOverlayPermission = onRequestOverlayPermission,
              onStartOverlay = onStartOverlay,
              onStopOverlay = onStopOverlay,
              onPickImage = onPickImage,
              onOpenSettings = { currentDestination = AppDestination.SETTINGS },
              onShowMessage = showMessage,
            )

          AppDestination.HISTORY ->
            HistoryScreen(
              viewModel = historyViewModel,
              onShowMessage = showMessage,
            )

          AppDestination.GLOSSARY ->
            GlossaryScreen(
              viewModel = glossaryViewModel,
              prefillPair = incomingGlossaryPair,
              onConsumePrefill = onConsumeIncomingGlossary,
              onShowMessage = showMessage,
            )

          AppDestination.SETTINGS ->
            SettingsScreen(
              viewModel = settingsViewModel,
              onShowMessage = showMessage,
            )
        }
      }
    }
  }
}
