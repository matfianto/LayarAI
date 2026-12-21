package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.GlossaryTermEntity
import com.example.ui.GlossaryViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.GlossaryTermDialog

@Composable
fun GlossaryScreen(
  viewModel: GlossaryViewModel,
  prefillPair: Pair<String, String>?,
  onConsumePrefill: () -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val terms by viewModel.filteredTerms.collectAsStateWithLifecycle()
  val allTerms by viewModel.allTerms.collectAsStateWithLifecycle()
  val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

  var editingTerm by remember { mutableStateOf<GlossaryTermEntity?>(null) }
  var showAddDialog by remember { mutableStateOf(false) }
  var prefillSource by remember { mutableStateOf("") }
  var prefillTarget by remember { mutableStateOf("") }

  LaunchedEffect(prefillPair) {
    if (prefillPair != null) {
      prefillSource = prefillPair.first
      prefillTarget = prefillPair.second
      editingTerm = null
      showAddDialog = true
      onConsumePrefill()
    }
  }

  val activeCount = allTerms.count { it.isEnabled }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(modifier = Modifier.fillMaxSize().widthIn(max = 720.dp)) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Glosarium Istilah Khusus", style = MaterialTheme.typography.headlineSmall)
            Text(
              "Istilah aktif otomatis disertakan ke prompt AI saat menerjemahkan.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
          ) {
            Text(
              text = "$activeCount/${allTerms.size} aktif",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }

        OutlinedTextField(
          value = searchQuery,
          onValueChange = { viewModel.updateSearch(it) },
          placeholder = { Text("Cari istilah atau catatan...") },
          leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
          trailingIcon = {
            if (searchQuery.isNotEmpty()) {
              IconButton(onClick = { viewModel.updateSearch("") }) {
                Icon(Icons.Outlined.Close, contentDescription = "Bersihkan pencarian")
              }
            }
          },
          singleLine = true,
          shape = RoundedCornerShape(16.dp),
          modifier = Modifier.fillMaxWidth().testTag("glossary_search_input"),
        )
      }

      if (terms.isEmpty()) {
        EmptyStateView(
          title = "Glosarium Masih Kosong",
          subtitle =
            "Tambahkan nama karakter, istilah teknis, atau frasa khusus agar terjemahan AI selalu konsisten.",
          actionLabel = "Tambah Istilah",
          onAction = {
            prefillSource = ""
            prefillTarget = ""
            editingTerm = null
            showAddDialog = true
          },
        )
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(terms, key = { it.id }) { term ->
            Card(
              shape = RoundedCornerShape(18.dp),
              colors =
                CardDefaults.cardColors(
                  containerColor =
                    if (term.isEnabled) MaterialTheme.colorScheme.surface
                    else MaterialTheme.colorScheme.surfaceContainerLow
                ),
              elevation = CardDefaults.cardElevation(defaultElevation = if (term.isEnabled) 1.dp else 0.dp),
              modifier = Modifier.fillMaxWidth().testTag("glossary_card_${term.id}"),
            ) {
              Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(
                      text = term.sourceTerm,
                      style = MaterialTheme.typography.titleMedium,
                      color =
                        if (term.isEnabled) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                      imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.primary,
                      modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                      text = term.targetTerm,
                      style = MaterialTheme.typography.titleMedium,
                      fontWeight = FontWeight.Bold,
                      color =
                        if (term.isEnabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  Switch(
                    checked = term.isEnabled,
                    onCheckedChange = { viewModel.toggleEnabled(term) },
                  )
                }

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = term.note.ifBlank { "Tanpa catatan konteks" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                  )
                  Row {
                    IconButton(
                      onClick = {
                        editingTerm = term
                        showAddDialog = true
                      }
                    ) {
                      Icon(
                        Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.cd_edit_item),
                        modifier = Modifier.size(19.dp),
                      )
                    }
                    IconButton(
                      onClick = {
                        viewModel.deleteTerm(term.id)
                        onShowMessage("Istilah \"${term.sourceTerm}\" dihapus.")
                      }
                    ) {
                      Icon(
                        Icons.Filled.Delete,
                        contentDescription = stringResource(R.string.cd_delete_item),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp),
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

    FloatingActionButton(
      onClick = {
        prefillSource = ""
        prefillTarget = ""
        editingTerm = null
        showAddDialog = true
      },
      containerColor = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(end = 20.dp, bottom = 20.dp)
          .testTag("add_glossary_fab"),
    ) {
      Icon(Icons.Filled.Add, contentDescription = "Tambah istilah glosarium")
    }
  }

  if (showAddDialog) {
    val edit = editingTerm
    GlossaryTermDialog(
      title = if (edit != null) "Edit Istilah" else "Tambah Istilah Baru",
      initialSource = edit?.sourceTerm ?: prefillSource,
      initialTarget = edit?.targetTerm ?: prefillTarget,
      initialNote = edit?.note ?: "",
      onDismiss = {
        showAddDialog = false
        editingTerm = null
      },
      onConfirm = { source, target, note ->
        viewModel.saveTerm(
          id = edit?.id ?: 0L,
          source = source,
          target = target,
          note = note,
          enabled = edit?.isEnabled ?: true,
        )
        showAddDialog = false
        editingTerm = null
        onShowMessage("Istilah \"$source\" disimpan.")
      },
    )
  }
}
