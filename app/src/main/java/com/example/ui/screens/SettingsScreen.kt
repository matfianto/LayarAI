package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.ProviderPreset
import com.example.data.TranslationStyle
import com.example.ui.SettingsViewModel
import com.example.ui.components.DisplayModeToggle
import com.example.ui.components.ScriptPickerRow
import com.example.ui.theme.SuccessGreen
import java.util.Locale

private val targetLanguagePresets =
  listOf("Bahasa Indonesia", "English", "العربية", "日本語", "한국어", "中文")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  viewModel: SettingsViewModel,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val draft = state.draft

  var showApiKey by remember { mutableStateOf(false) }
  var pickingModelForVision by remember { mutableStateOf<Boolean?>(null) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column {
          Text("Pengaturan BYOK & OCR", style = MaterialTheme.typography.headlineSmall)
          Text(
            "Konfigurasi endpoint OpenAI-compatible dan preferensi terjemahan layar Anda.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // Provider Presets Card
      item {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text("Preset Provider AI", style = MaterialTheme.typography.titleMedium)

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(ProviderPreset.entries) { preset ->
                val selected = preset == draft.preset
                FilterChip(
                  selected = selected,
                  onClick = { viewModel.selectPreset(preset) },
                  label = { Text(preset.label) },
                  modifier = Modifier.testTag("preset_chip_${preset.name.lowercase()}"),
                )
              }
            }

            Text(
              text = draft.preset.description,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = draft.baseUrl,
              onValueChange = { url -> viewModel.updateDraft { it.copy(baseUrl = url) } },
              label = { Text("Base URL OpenAI-Compatible") },
              placeholder = { Text("https://api.openai.com/v1") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth().testTag("settings_base_url_input"),
            )

            OutlinedTextField(
              value = draft.apiKey,
              onValueChange = { key -> viewModel.updateDraft { it.copy(apiKey = key) } },
              label = { Text("API Key (BYOK)") },
              placeholder = {
                Text(if (draft.isLocalEndpoint) "Opsional untuk endpoint lokal" else "sk-...")
              },
              singleLine = true,
              visualTransformation =
                if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(onClick = { showApiKey = !showApiKey }) {
                  Icon(
                    imageVector =
                      if (showApiKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                    contentDescription = stringResource(R.string.cd_toggle_password),
                  )
                }
              },
              supportingText = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    Icons.Outlined.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                  )
                  Spacer(Modifier.width(4.dp))
                  Text("Dienkripsi lokal dengan Android Keystore & dikecualikan dari backup.")
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("settings_api_key_input"),
            )

            OutlinedTextField(
              value = draft.textModel,
              onValueChange = { m -> viewModel.updateDraft { it.copy(textModel = m) } },
              label = { Text("Model Teks") },
              placeholder = { Text("Contoh: gpt-4o-mini") },
              singleLine = true,
              trailingIcon = {
                if (state.availableModels.isNotEmpty()) {
                  TextButton(onClick = { pickingModelForVision = false }) {
                    Text("Pilih")
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("settings_text_model_input"),
            )

            OutlinedTextField(
              value = draft.visionModel,
              onValueChange = { m -> viewModel.updateDraft { it.copy(visionModel = m) } },
              label = { Text("Model Vision (Aksara Arab / Gambar)") },
              placeholder = { Text("Contoh: gpt-4o-mini / google/gemini-2.0-flash-001") },
              singleLine = true,
              trailingIcon = {
                if (state.availableModels.isNotEmpty()) {
                  TextButton(onClick = { pickingModelForVision = true }) {
                    Text("Pilih")
                  }
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("settings_vision_model_input"),
            )

            // Eksperimen kecepatan (saran No. 5): model Vision lite lebih
            // cepat, tapi BELUM teruji untuk OCR kaligrafi Arab. Ketuk salah
            // satu, Simpan, lalu bandingkan akurasi vs kecepatan dengan
            // gemini/gemini-3-flash-preview di 3-5 postingan yang sama.
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = {
                  viewModel.updateDraft {
                    it.copy(visionModel = com.example.data.VisionModelExperiments.LITE_35)
                  }
                },
                modifier = Modifier.weight(1f),
              ) {
                Text("Coba Lite 3.5", maxLines = 1)
              }
              OutlinedButton(
                onClick = {
                  viewModel.updateDraft {
                    it.copy(visionModel = com.example.data.VisionModelExperiments.LITE_31)
                  }
                },
                modifier = Modifier.weight(1f),
              ) {
                Text("Coba Lite 3.1", maxLines = 1)
              }
            }
            Text(
              text = "Model lite: lebih cepat, akurasi OCR belum teruji. Kalau huruf kecil salah baca, kembali ke gemini-3-flash-preview.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              OutlinedButton(
                onClick = { viewModel.fetchModels() },
                enabled = !state.isLoadingModels,
                modifier = Modifier.weight(1f).testTag("fetch_models_button"),
              ) {
                if (state.isLoadingModels) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                  Icon(
                    Icons.Filled.CloudDownload,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_fetch_models), maxLines = 1)
              }
              OutlinedButton(
                onClick = { viewModel.testConnection() },
                enabled = !state.isTesting,
                modifier = Modifier.weight(1f).testTag("test_connection_button"),
              ) {
                if (state.isTesting) {
                  CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                  Icon(
                    Icons.Filled.WifiTethering,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                  )
                }
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_test_connection), maxLines = 1)
              }
            }

            AnimatedVisibility(visible = state.statusMessage != null) {
              val isError = state.statusIsError
              Surface(
                shape = RoundedCornerShape(12.dp),
                color =
                  if (isError) MaterialTheme.colorScheme.errorContainer
                  else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Row(
                  modifier = Modifier.padding(12.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector =
                      if (isError) Icons.Outlined.ErrorOutline else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = if (isError) MaterialTheme.colorScheme.error else SuccessGreen,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = state.statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color =
                      if (isError) MaterialTheme.colorScheme.onErrorContainer
                      else MaterialTheme.colorScheme.onPrimaryContainer,
                  )
                }
              }
            }
          }
        }
      }

      // Translation Preferences Card
      item {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Text("Preferensi Terjemahan & Overlay", style = MaterialTheme.typography.titleMedium)

            Text(
              "Bahasa Target",
              style = MaterialTheme.typography.labelLarge,
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(targetLanguagePresets) { lang ->
                FilterChip(
                  selected = draft.targetLanguage.equals(lang, ignoreCase = true),
                  onClick = { viewModel.updateDraft { it.copy(targetLanguage = lang) } },
                  label = { Text(lang) },
                )
              }
            }
            OutlinedTextField(
              value = draft.targetLanguage,
              onValueChange = { lang -> viewModel.updateDraft { it.copy(targetLanguage = lang) } },
              label = { Text("Bahasa Target Kustom") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )

            Text("Aksara OCR Default", style = MaterialTheme.typography.labelLarge)
            ScriptPickerRow(
              selectedScript = draft.sourceScript,
              onSelectScript = { s -> viewModel.updateDraft { it.copy(sourceScript = s) } },
            )

            Text("Mode Tampilan Default", style = MaterialTheme.typography.labelLarge)
            DisplayModeToggle(
              selectedMode = draft.displayMode,
              onSelectMode = { mode -> viewModel.updateDraft { it.copy(displayMode = mode) } },
            )

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  "Selalu gunakan Vision OCR",
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
                Text(
                  "Akurat untuk font artistik/komik, tetapi menggunakan token gambar lebih besar.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.width(12.dp))
              Switch(
                checked = draft.useVisionForAll,
                onCheckedChange = { checked ->
                  viewModel.updateDraft { it.copy(useVisionForAll = checked) }
                },
              )
            }

            Text("Gaya Terjemahan", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(TranslationStyle.entries) { style ->
                FilterChip(
                  selected = draft.translationStyle == style,
                  onClick = { viewModel.updateDraft { it.copy(translationStyle = style) } },
                  label = { Text(style.label) },
                )
              }
            }

            Column {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text("Temperatur AI", style = MaterialTheme.typography.labelLarge)
                Text(
                  String.format(Locale.US, "%.1f", draft.temperature),
                  style = MaterialTheme.typography.labelLarge,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Slider(
                value = draft.temperature,
                onValueChange = { t -> viewModel.updateDraft { it.copy(temperature = t) } },
                valueRange = 0f..1.2f,
                steps = 11,
              )
            }

            OutlinedTextField(
              value = draft.customSystemPrompt,
              onValueChange = { p -> viewModel.updateDraft { it.copy(customSystemPrompt = p) } },
              label = { Text("Instruksi System Prompt Tambahan (opsional)") },
              placeholder = { Text("Contoh: Pertahankan honorifik Jepang (-san, -chan).") },
              minLines = 2,
              maxLines = 4,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      item {
        Button(
          onClick = {
            viewModel.save()
            onShowMessage("Pengaturan BYOK disimpan.")
          },
          modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_settings_button"),
        ) {
          Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text("Simpan Pengaturan")
        }
      }

      item { Spacer(Modifier.height(16.dp)) }
    }
  }

  pickingModelForVision?.let { isVision ->
    ModalBottomSheet(
      onDismissRequest = { pickingModelForVision = null },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(
          text = if (isVision) "Pilih Model Vision" else "Pilih Model Teks",
          style = MaterialTheme.typography.titleLarge,
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(
          modifier = Modifier.fillMaxWidth().height(360.dp),
          contentPadding = PaddingValues(bottom = 24.dp),
        ) {
          items(state.availableModels) { modelId ->
            Surface(
              modifier =
                Modifier.fillMaxWidth()
                  .clickable {
                    viewModel.updateDraft {
                      if (isVision) it.copy(visionModel = modelId)
                      else it.copy(textModel = modelId)
                    }
                    pickingModelForVision = null
                  },
              color = MaterialTheme.colorScheme.surface,
            ) {
              Text(
                text = modelId,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = 14.dp, horizontal = 4.dp),
              )
            }
          }
        }
      }
    }
  }
}
