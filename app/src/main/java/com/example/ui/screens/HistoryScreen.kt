package com.example.ui.screens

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
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.SourceScript
import com.example.data.local.TranslationHistoryEntity
import com.example.ui.HistoryViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlossaryTermDialog
import com.example.ui.components.copyTextToClipboard
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
  viewModel: HistoryViewModel,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val items by viewModel.items.collectAsStateWithLifecycle()
  val filter by viewModel.filter.collectAsStateWithLifecycle()
  var selectedEntry by remember { mutableStateOf<TranslationHistoryEntity?>(null) }
  var showClearAllDialog by remember { mutableStateOf(false) }
  var glossaryPair by remember { mutableStateOf<Pair<String, String>?>(null) }

  val dateFormat = remember { SimpleDateFormat("d MMM, HH:mm", Locale.forLanguageTag("id-ID")) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
      // Header + Search
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text("Riwayat Terjemahan", style = MaterialTheme.typography.headlineSmall)
            Text(
              "Tersimpan lokal di perangkat (${items.size} tampil)",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (items.isNotEmpty()) {
            IconButton(
              onClick = { showClearAllDialog = true },
              modifier = Modifier.testTag("clear_all_history_button"),
            ) {
              Icon(
                imageVector = Icons.Outlined.DeleteSweep,
                contentDescription = "Hapus semua riwayat",
              )
            }
          }
        }

        OutlinedTextField(
          value = filter.query,
          onValueChange = { viewModel.updateQuery(it) },
          placeholder = { Text("Cari teks asli atau terjemahan...") },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          trailingIcon = {
            if (filter.query.isNotEmpty()) {
              IconButton(onClick = { viewModel.updateQuery("") }) {
                Icon(Icons.Outlined.Close, contentDescription = "Bersihkan pencarian")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("history_search_input"),
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            FilterChip(
              selected = filter.favoritesOnly,
              onClick = { viewModel.toggleFavoritesOnly() },
              label = { Text("Favorit") },
              leadingIcon = {
                Icon(
                  imageVector =
                    if (filter.favoritesOnly) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                  contentDescription = null,
                  modifier = Modifier.size(16.dp),
                )
              },
            )
          }
          item {
            FilterChip(
              selected = filter.scriptFilter == null,
              onClick = { viewModel.setScriptFilter(null) },
              label = { Text("Semua Aksara") },
            )
          }
          items(SourceScript.entries) { script ->
            FilterChip(
              selected = filter.scriptFilter == script,
              onClick = {
                viewModel.setScriptFilter(if (filter.scriptFilter == script) null else script)
              },
              label = { Text("${script.sampleGlyph} ${script.shortLabel}") },
            )
          }
        }
      }

      if (items.isEmpty()) {
        EmptyStateView(
          title = "Belum Ada Riwayat",
          subtitle =
            "Hasil terjemahan dari tombol melayang maupun pilihan gambar akan otomatis disimpan di sini.",
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(items, key = { it.id }) { entry ->
            val scriptEnum =
              SourceScript.entries.firstOrNull { it.name == entry.sourceScript } ?: SourceScript.LATIN
            Card(
              shape = RoundedCornerShape(18.dp),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              elevation = CardDefaults.cardElevation(defaultElevation = 0.75.dp),
              modifier =
                Modifier.fillMaxWidth()
                  .clickable { selectedEntry = entry }
                  .testTag("history_card_${entry.id}"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                  ) {
                    Text(
                      text = "${scriptEnum.shortLabel} → ${entry.targetLanguage}",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onPrimaryContainer,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                  }
                  Text(
                    text = dateFormat.format(Date(entry.createdAt)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }

                Text(
                  text = entry.sourceText,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = entry.translatedText,
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                  maxLines = 3,
                  overflow = TextOverflow.Ellipsis,
                )

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text =
                      "${if (entry.usedVisionOcr) "Vision" else "ML Kit"} · ${entry.providerLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                  )
                  Row {
                    IconButton(onClick = { viewModel.toggleFavorite(entry) }) {
                      Icon(
                        imageVector =
                          if (entry.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = stringResource(R.string.cd_favorite),
                        tint =
                          if (entry.isFavorite) MaterialTheme.colorScheme.secondary
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                    IconButton(
                      onClick = {
                        copyTextToClipboard(context, entry.translatedText)
                        onShowMessage("Terjemahan disalin.")
                      }
                    ) {
                      Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_text),
                        modifier = Modifier.size(20.dp),
                      )
                    }
                    IconButton(
                      onClick = {
                        viewModel.deleteEntry(entry.id)
                        onShowMessage("Riwayat dihapus.")
                      }
                    ) {
                      Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.cd_delete_item),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  selectedEntry?.let { entry ->
    val blocks = remember(entry.blocksJson) { viewModel.parseBlocks(entry.blocksJson) }
    ModalBottomSheet(
      onDismissRequest = { selectedEntry = null },
      sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item {
          Text("Detail Terjemahan", style = MaterialTheme.typography.titleLarge)
          Text(
            "${entry.providerLabel} · ${entry.modelUsed} · ${if (entry.usedVisionOcr) "Vision OCR" else "ML Kit OCR"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (entry.summary.isNotBlank()) {
          item {
            Surface(
              shape = RoundedCornerShape(14.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text(
                  "Ringkasan",
                  style = MaterialTheme.typography.labelMedium,
                  color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(4.dp))
                Text(entry.summary, style = MaterialTheme.typography.bodyMedium)
              }
            }
          }
        }
        item {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
              onClick = {
                copyTextToClipboard(context, entry.translatedText)
                onShowMessage("Terjemahan disalin.")
              },
              modifier = Modifier.weight(1f),
            ) {
              Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Salin Terjemahan")
            }
            TextButton(
              onClick = {
                glossaryPair = entry.sourceText.take(60) to entry.translatedText.take(60)
              }
            ) {
              Icon(Icons.Filled.BookmarkAdd, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("+ Glosarium")
            }
          }
        }
        if (blocks.isNotEmpty()) {
          item {
            HorizontalDivider()
            Spacer(Modifier.height(6.dp))
            Text("Blok Teks (${blocks.size})", style = MaterialTheme.typography.titleMedium)
          }
          items(blocks) { block ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              color = MaterialTheme.colorScheme.surfaceContainerLow,
              modifier = Modifier.fillMaxWidth(),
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
                  Text(block.translatedText, style = MaterialTheme.typography.bodyMedium)
                }
                IconButton(
                  onClick = {
                    glossaryPair = block.originalText.take(60) to block.translatedText.take(60)
                  }
                ) {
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
    }
  }

  glossaryPair?.let { (src, tgt) ->
    GlossaryTermDialog(
      title = "Tambah ke Glosarium",
      initialSource = src,
      initialTarget = tgt,
      initialNote = "",
      onDismiss = { glossaryPair = null },
      onConfirm = { source, target, note ->
        viewModel.addToGlossary(source, target, note)
        glossaryPair = null
        onShowMessage("Ditambahkan ke glosarium.")
      },
    )
  }

  if (showClearAllDialog) {
    AlertDialog(
      onDismissRequest = { showClearAllDialog = false },
      title = { Text("Hapus Semua Riwayat?") },
      text = {
        Text("Seluruh riwayat terjemahan lokal di perangkat akan dihapus permanen.")
      },
      confirmButton = {
        Button(
          onClick = {
            viewModel.clearAll()
            showClearAllDialog = false
            onShowMessage("Semua riwayat dihapus.")
          }
        ) {
          Text(stringResource(R.string.action_delete))
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearAllDialog = false }) {
          Text(stringResource(R.string.action_cancel))
        }
      },
    )
  }
}
