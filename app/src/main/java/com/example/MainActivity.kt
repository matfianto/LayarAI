package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.example.overlay.ScreenCaptureService
import com.example.ui.HomeTranslatorViewModel
import com.example.ui.LayarAiApp
import com.example.ui.LayarViewModelFactory
import com.example.ui.theme.LayarAiTheme

class MainActivity : ComponentActivity() {
  private lateinit var viewModelFactory: LayarViewModelFactory
  private lateinit var homeViewModel: HomeTranslatorViewModel

  private var hasOverlayPermission by mutableStateOf(false)
  private var incomingGlossaryPair by mutableStateOf<Pair<String, String>?>(null)

  private val imagePickerLauncher =
    registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
      if (uri != null) {
        homeViewModel.translatePickedImage(this, uri)
      }
    }

  private val mediaProjectionLauncher =
    registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      val data = result.data
      if (result.resultCode == Activity.RESULT_OK && data != null) {
        ScreenCaptureService.start(this, result.resultCode, data)
      } else {
        Toast.makeText(
            this,
            "Izin tangkap layar dibatalkan.",
            Toast.LENGTH_SHORT,
          )
          .show()
      }
    }

  private val overlaySettingsLauncher =
    registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
      hasOverlayPermission = Settings.canDrawOverlays(this)
      if (hasOverlayPermission) {
        requestScreenCaptureAndStart()
      } else {
        Toast.makeText(
            this,
            "Izin tampil di atas aplikasi lain diperlukan untuk tombol melayang.",
            Toast.LENGTH_LONG,
          )
          .show()
      }
    }

  private val notificationPermissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) {
      proceedOverlayLaunch()
    }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val app = application as LayarAiApplication
    viewModelFactory = LayarViewModelFactory(app)
    homeViewModel = ViewModelProvider(this, viewModelFactory)[HomeTranslatorViewModel::class.java]
    hasOverlayPermission = Settings.canDrawOverlays(this)
    extractIncomingGlossary(intent)

    setContent {
      LayarAiTheme {
        LayarAiApp(
          factory = viewModelFactory,
          hasOverlayPermission = hasOverlayPermission,
          incomingGlossaryPair = incomingGlossaryPair,
          onConsumeIncomingGlossary = { incomingGlossaryPair = null },
          onRequestOverlayPermission = { openOverlayPermissionSettings() },
          onStartOverlay = { startOverlayFlow() },
          onStopOverlay = { ScreenCaptureService.stop(this) },
          onPickImage = {
            imagePickerLauncher.launch(
              PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
          },
          homeViewModel = homeViewModel,
        )
      }
    }
  }

  override fun onResume() {
    super.onResume()
    hasOverlayPermission = Settings.canDrawOverlays(this)
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    extractIncomingGlossary(intent)
  }

  private fun extractIncomingGlossary(intent: Intent?) {
    val src = intent?.getStringExtra(EXTRA_GLOSSARY_SOURCE)?.takeIf { it.isNotBlank() }
    val tgt = intent?.getStringExtra(EXTRA_GLOSSARY_TARGET)?.takeIf { it.isNotBlank() }
    if (src != null && tgt != null) {
      incomingGlossaryPair = src to tgt
      intent.removeExtra(EXTRA_GLOSSARY_SOURCE)
      intent.removeExtra(EXTRA_GLOSSARY_TARGET)
    }
  }

  private fun startOverlayFlow() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        return
      }
    }
    proceedOverlayLaunch()
  }

  private fun proceedOverlayLaunch() {
    if (!Settings.canDrawOverlays(this)) {
      openOverlayPermissionSettings()
      return
    }
    requestScreenCaptureAndStart()
  }

  private fun openOverlayPermissionSettings() {
    val intent =
      Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:$packageName"),
      )
    overlaySettingsLauncher.launch(intent)
  }

  private fun requestScreenCaptureAndStart() {
    val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    mediaProjectionLauncher.launch(manager.createScreenCaptureIntent())
  }

  companion object {
    const val EXTRA_GLOSSARY_SOURCE = "extra_glossary_source"
    const val EXTRA_GLOSSARY_TARGET = "extra_glossary_target"
  }
}
