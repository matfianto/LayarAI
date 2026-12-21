package com.example.ui.screens

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.DisplayMode
import com.example.data.TranslatedBlock
import com.example.data.TranslationResult
import com.example.ui.HomeTranslatorViewModel
import com.example.ui.ImageTranslateState
import com.example.ui.components.DisplayModeToggle
import com.example.ui.components.GlossaryTermDialog
import com.example.ui.components.ScriptPickerRow
import com.example.ui.components.StatusPill
import com.example.ui.components.copyTextToClipboard
import com.example.ui.theme.OverlayDarkScrim
import com.example.ui.theme.OverlayLightScrim
import com.example.ui.theme.SuccessGreen
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
  viewModel: HomeTranslatorViewModel,
  hasOverlayPermission: Boolean,
  onRequestOverlayPermission: () -> Unit,
  onStartOverlay: () -> Unit,
  onStopOverlay: () -> Unit,
  onPickImage: () -> Unit,
  onOpenSettings: () -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val config by viewModel.config.collectAsStateWithLifecycle()
  val overlayStatus by viewModel.overlayStatus.collectAsStateWithLifecycle()
  val historyCount by viewModel.historyCount.collectAsStateWithLifecycle()
  val glossaryCount by viewModel.activeGlossaryCount.collectAsStateWithLifecycle()
  val imageState by viewModel.imageState.collectAsStateWithLifecycle()

  var inspectedBlock by remember { mutableStateOf<TranslatedBlock?>(null) }
  var glossaryDraftBlock by remember { mutableStateOf<TranslatedBlock?>(null) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 720.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Hero Banner Card
      item {
        HeroBannerCard(
          overlayRunning = overlayStatus.isRunning,
          hasApiKey = config.hasApiKey,
          providerLabel = config.preset.label,
          activeScript = config.sourceScript.shortLabel,
          onStartStopOverlay = {
            if (overlayStatus.isRunning) onStopOverlay() else onStartOverlay()
          },
          onPickImage = onPickImage,
        )
      }

      // API Key setup banner when missing
      if (!config.hasApiKey) {
        item {
          Card(
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
              ),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth().clickable { onOpenSettings() }.testTag("setup_api_banner"),
          ) {
            Row(
              modifier = Modifier.padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Key,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.secondary,
                  modifier = Modifier.padding(10.dp).size(22.dp),
                )
              }
              Spacer(Modifier.width(12.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = "Hubungkan API BYOK Anda",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                Text(
                  text = "Masukkan kunci OpenAI, OpenRouter, Groq, atau Custom endpoint untuk mulai menerjemahkan.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                )
              }
              Icon(
                imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
          }
        }
      }

      // Status Grid Row
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricTile(
            title = "Izin Overlay",
            value = if (hasOverlayPermission) "Siap" else "Belum",
            accent = if (hasOverlayPermission) SuccessGreen else MaterialTheme.colorScheme.secondary,
            modifier =
              Modifier.weight(1f)
                .clickable { if (!hasOverlayPermission) onRequestOverlayPermission() }
                .testTag("metric_overlay_permission"),
          )
          MetricTile(
            title = "Glosarium",
            value = "$glossaryCount aktif",
            accent = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            title = "Riwayat",
            value = "$historyCount item",
            accent = MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.weight(1f),
          )
        }
      }

      // Quick Controls Section
      item {
        Card(
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column {
                Text(
                  text = "Aksara Sumber OCR",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text = "Target: ${config.targetLanguage} · ${config.translationStyle.label}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (config.sourceScript.usesVisionByDefault || config.useVisionForAll) {
                StatusPill(
                  text = "Vision AI",
                  dotColor = MaterialTheme.colorScheme.secondary,
                  containerColor = MaterialTheme.colorScheme.secondaryContainer,
                  contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
              }
            }

            ScriptPickerRow(
              selectedScript = config.sourceScript,
              onSelectScript = { viewModel.selectScript(it) },
            )

            AnimatedVisibility(visible = config.sourceScript.usesVisionByDefault) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp),
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "Aksara Arab diproses via Vision OCR (${config.effectiveVisionModel}) agar ligatur & arah kanan-ke-kiri akurat.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                  )
                }
              }
            }

            Text(
              text = "Mode Tampilan Hasil",
              style = MaterialTheme.typography.titleMedium,
            )
            DisplayModeToggle(
              selectedMode = config.displayMode,
              onSelectMode = { viewModel.selectDisplayMode(it) },
            )
          }
        }
      }

      // Interactive Image Translation Canvas / Result Area
      item {
        when (val state = imageState) {
          ImageTranslateState.Idle -> {
            Card(
              shape = RoundedCornerShape(20.dp),
              colors =
                CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Outlined.Translate,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(32.dp),
                )
                Text(
                  text = "Siap Menerjemahkan",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text =
                    "Gunakan tombol melayang untuk aplikasi lain, atau pilih screenshot dari galeri untuk pratinjau OCR interaktif di sini.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          is ImageTranslateState.Processing -> {
            Card(
              shape = RoundedCornerShape(20.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
              ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                Text(
                  text = state.stepLabel,
                  style = MaterialTheme.typography.titleMedium,
                )
                TextButton(onClick = { viewModel.cancelProcessing() }) {
                  Text(stringResource(R.string.action_cancel))
                }
              }
            }
          }

          is ImageTranslateState.Error -> {
            Card(
              shape = RoundedCornerShape(20.dp),
              colors =
                CardDefaults.cardColors(
                  containerColor = MaterialTheme.colorScheme.errorContainer
                ),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                  )
                  Spacer(Modifier.width(8.dp))
                  Text(
                    text = "Terjemahan Gagal",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                  )
                }
                Text(
                  text = state.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  if (state.bitmap != null) {
                    Button(onClick = { viewModel.retranslateCurrentImage() }) {
                      Text("Coba Lagi")
                    }
                  }
                  OutlinedButton(onClick = onOpenSettings) {
                    Text("Cek Pengaturan")
                  }
                }
              }
            }
          }

          is ImageTranslateState.Success -> {
            ImageTranslationResultCard(
              bitmap = state.bitmap,
              result = state.result,
              displayMode = config.displayMode,
              onSwitchMode = { viewModel.selectDisplayMode(it) },
              onRetranslate = { viewModel.retranslateCurrentImage() },
              onClear = { viewModel.clearImagePreview() },
              onInspectBlock = { inspectedBlock = it },
              onCopyAll = {
                copyTextToClipboard(context, state.result.translatedTextCombined)
                onShowMessage("Seluruh terjemahan disalin.")
              },
              onAddGlossary = { glossaryDraftBlock = it },
            )
          }
        }
      }

      item { Spacer(Modifier.height(12.dp)) }
    }
  }

  // Block Detail Dialog
  inspectedBlock?.let { block ->
    AlertDialog(
      onDismissRequest = { inspectedBlock = null },
      title = { Text("Detail Blok Teks", style = MaterialTheme.typography.titleLarge) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            "Teks Asli",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              block.originalText,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(12.dp),
            )
          }
          Text(
            "Terjemahan AI",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              block.translatedText,
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
              modifier = Modifier.padding(12.dp),
            )
          }
        }
      },
      confirmButton = {
        Button(
          onClick = {
            copyTextToClipboard(context, block.translatedText)
            onShowMessage("Terjemahan blok disalin.")
            inspectedBlock = null
          }
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Salin")
        }
      },
      dismissButton = {
        TextButton(
          onClick = {
            glossaryDraftBlock = block
            inspectedBlock = null
          }
        ) {
          Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("+ Glosarium")
        }
      },
    )
  }

  glossaryDraftBlock?.let { block ->
    GlossaryTermDialog(
      title = "Tambah ke Glosarium",
      initialSource = block.originalText.take(60),
      initialTarget = block.translatedText.take(60),
      initialNote = "",
      onDismiss = { glossaryDraftBlock = null },
      onConfirm = { source, target, note ->
        viewModel.addToGlossary(source, target, note)
        glossaryDraftBlock = null
        onShowMessage("Istilah \"$source\" ditambahkan ke glosarium.")
      },
    )
  }
}

@Composable
private fun HeroBannerCard(
  overlayRunning: Boolean,
  hasApiKey: Boolean,
  providerLabel: String,
  activeScript: String,
  onStartStopOverlay: () -> Unit,
  onPickImage: () -> Unit,
) {
  Card(
    shape = RoundedCornerShape(26.dp),
    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Box(modifier = Modifier.fillMaxWidth()) {
      Image(
        painter = painterResource(id = R.drawable.img_hero_translator_1797779271624),
        contentDescription = stringResource(R.string.cd_hero_banner),
        contentScale = ContentScale.Crop,
        modifier = Modifier.matchParentSize(),
      )
      Box(
        modifier =
          Modifier.matchParentSize()
            .background(
              Brush.verticalGradient(
                colors =
                  listOf(
                    Color(0xD80A3636),
                    Color(0xEB072929),
                  )
              )
            )
      )
      Column(
        modifier = Modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusPill(
            text = if (overlayRunning) "Melayang Aktif" else "Siap Dipindai",
            dotColor = if (overlayRunning) Color(0xFF6AD5A6) else Color(0xFFF4A26E),
            containerColor = Color.White.copy(alpha = 0.16f),
            contentColor = Color.White,
          )
          Text(
            text = "$providerLabel · $activeScript",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.85f),
          )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = "Terjemahkan Layar Instan",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
          )
          Text(
            text =
              if (hasApiKey)
                "Ketuk tombol melayang di aplikasi mana pun atau pilih tangkapan layar."
              else "Hubungkan API BYOK Anda lalu aktifkan tombol melayang untuk mulai.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.86f),
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onStartStopOverlay,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = if (overlayRunning) Color(0xFFE07A3F) else Color(0xFF5FD0CC),
                contentColor = if (overlayRunning) Color.White else Color(0xFF002B2B),
              ),
            modifier = Modifier.weight(1f).testTag("toggle_overlay_button"),
          ) {
            Icon(
              imageVector = if (overlayRunning) Icons.Filled.StopCircle else Icons.Filled.Layers,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (overlayRunning) "Hentikan" else "Mulai Melayang",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          FilledTonalButton(
            onClick = onPickImage,
            colors =
              ButtonDefaults.filledTonalButtonColors(
                containerColor = Color.White.copy(alpha = 0.2f),
                contentColor = Color.White,
              ),
            modifier = Modifier.weight(1f).testTag("pick_image_button"),
          ) {
            Icon(
              imageVector = Icons.Filled.Image,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
              text = "Pilih Gambar",
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun MetricTile(
  title: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Card(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
      Box(
        modifier = Modifier.size(width = 22.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(accent)
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun ImageTranslationResultCard(
  bitmap: Bitmap,
  result: TranslationResult,
  displayMode: DisplayMode,
  onSwitchMode: (DisplayMode) -> Unit,
  onRetranslate: () -> Unit,
  onClear: () -> Unit,
  onInspectBlock: (TranslatedBlock) -> Unit,
  onCopyAll: () -> Unit,
  onAddGlossary: (TranslatedBlock) -> Unit,
) {
  var showOverlayOnImage by remember { mutableStateOf(true) }
  val aspect =
    (bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)).coerceIn(0.45f, 2.0f)

  Card(
    shape = RoundedCornerShape(22.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Hasil Terjemahan (${result.blocks.size} blok)",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text =
              "${if (result.usedVisionOcr) "Vision OCR" else "ML Kit OCR"} · ${result.modelUsed}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Row {
          IconButton(onClick = { showOverlayOnImage = !showOverlayOnImage }) {
            Icon(
              imageVector =
                if (showOverlayOnImage) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
              contentDescription = "Tampilkan atau sembunyikan overlay",
            )
          }
          IconButton(onClick = onRetranslate) {
            Icon(Icons.Filled.Refresh, contentDescription = "Terjemahkan ulang")
          }
          IconButton(onClick = onClear) {
            Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.action_close))
          }
        }
      }

      if (displayMode == DisplayMode.IN_PLACE) {
        BoxWithConstraints(
          modifier =
            Modifier.fillMaxWidth()
              .aspectRatio(aspect)
              .clip(RoundedCornerShape(16.dp))
              .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
          val density = LocalDensity.current
          val containerW = with(density) { maxWidth.toPx() }
          val containerH = with(density) { maxHeight.toPx() }

          Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Gambar yang diterjemahkan",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
          )

          if (showOverlayOnImage) {
            result.blocks.forEach { block ->
              val xPx = (block.box.left * containerW).roundToInt()
              val yPx = (block.box.top * containerH).roundToInt()
              val wDp = with(density) { (block.box.width * containerW).toDp() }.coerceAtLeast(52.dp)
              val bg = if (block.darkBackgroundHint) OverlayDarkScrim else OverlayLightScrim
              val fg = if (block.darkBackgroundHint) Color.White else Color(0xFF122020)

              Box(
                modifier =
                  Modifier.offset { IntOffset(xPx, yPx) }
                    .widthIn(min = wDp, max = maxWidth - with(density) { xPx.toDp() } - 4.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(bg)
                    .border(0.75.dp, Color(0x885FD0CC), RoundedCornerShape(6.dp))
                    .clickable { onInspectBlock(block) }
                    .padding(horizontal = 6.dp, vertical = 3.dp)
              ) {
                Text(
                  text = block.translatedText,
                  color = fg,
                  fontSize = 11.sp,
                  lineHeight = 14.sp,
                  maxLines = 4,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }

      // Summary card block
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            "Ringkasan AI",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = result.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }

      if (displayMode == DisplayMode.FLOATING_CARD) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          result.blocks.forEach { block ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier = Modifier.fillMaxWidth().clickable { onInspectBlock(block) },
            ) {
              Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top,
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                  Text(
                    block.originalText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Text(
                    block.translatedText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                  )
                }
                IconButton(onClick = { onAddGlossary(block) }) {
                  Icon(
                    Icons.Filled.BookmarkAdd,
                    contentDescription = stringResource(R.string.cd_add_glossary),
                    tint = MaterialTheme.colorScheme.primary,
                  )
                }
              }
            }
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = {
            val next =
              if (displayMode == DisplayMode.IN_PLACE) DisplayMode.FLOATING_CARD
              else DisplayMode.IN_PLACE
            onSwitchMode(next)
          },
          modifier = Modifier.weight(1f),
        ) {
          Text(if (displayMode == DisplayMode.IN_PLACE) "Lihat Kartu" else "Lihat In-Place")
        }
        Button(
          onClick = onCopyAll,
          modifier = Modifier.weight(1f).testTag("copy_all_translation_button"),
        ) {
          Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Salin Semua")
        }
      }
    }
  }
}
