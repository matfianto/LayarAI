package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.DisplayMode
import com.example.data.SourceScript

fun copyTextToClipboard(context: Context, text: String, label: String = "LayarAI") {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
  clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun ScriptPickerRow(
  selectedScript: SourceScript,
  onSelectScript: (SourceScript) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    contentPadding = PaddingValues(horizontal = 2.dp),
  ) {
    items(SourceScript.entries) { script ->
      val selected = script == selectedScript
      FilterChip(
        selected = selected,
        onClick = { onSelectScript(script) },
        modifier = Modifier.testTag("script_chip_${script.name.lowercase()}"),
        label = {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = script.sampleGlyph,
              fontWeight = FontWeight.Bold,
              color =
                if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else if (script.usesVisionByDefault) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.width(6.dp))
            Text(text = script.shortLabel)
            if (script.usesVisionByDefault) {
              Spacer(Modifier.width(4.dp))
              Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = "Menggunakan Vision AI",
                modifier = Modifier.size(14.dp),
              )
            }
          }
        },
        colors =
          FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
          ),
      )
    }
  }
}

@Composable
fun DisplayModeToggle(
  selectedMode: DisplayMode,
  onSelectMode: (DisplayMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Row(
      modifier = Modifier.padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      DisplayMode.entries.forEach { mode ->
        val selected = mode == selectedMode
        val icon =
          if (mode == DisplayMode.IN_PLACE) Icons.Outlined.Layers else Icons.Outlined.ViewAgenda
        Surface(
          modifier =
            Modifier.weight(1f)
              .clip(RoundedCornerShape(12.dp))
              .clickable { onSelectMode(mode) }
              .testTag("display_mode_${mode.name.lowercase()}"),
          shape = RoundedCornerShape(12.dp),
          color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
          shadowElevation = if (selected) 2.dp else 0.dp,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
          ) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint =
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (mode == DisplayMode.IN_PLACE) "In-Place" else "Kartu Ringkasan",
              style = MaterialTheme.typography.labelLarge,
              color =
                if (selected) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }
}

@Composable
fun StatusPill(
  text: String,
  dotColor: Color,
  containerColor: Color,
  contentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(50),
    color = containerColor,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor)
      )
      Spacer(Modifier.width(6.dp))
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = contentColor,
      )
    }
  }
}

@Composable
fun EmptyStateView(
  title: String,
  subtitle: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 40.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_empty_state_1797779264455),
      contentDescription = stringResource(R.string.cd_empty_state),
      modifier = Modifier.size(180.dp).clip(RoundedCornerShape(24.dp)),
      contentScale = ContentScale.Crop,
    )
    Spacer(Modifier.height(20.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      textAlign = TextAlign.Center,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(8.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyMedium,
      textAlign = TextAlign.Center,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (actionLabel != null && onAction != null) {
      Spacer(Modifier.height(20.dp))
      Button(onClick = onAction, modifier = Modifier.testTag("empty_state_action")) {
        Text(actionLabel)
      }
    }
  }
}

@Composable
fun GlossaryTermDialog(
  title: String,
  initialSource: String,
  initialTarget: String,
  initialNote: String,
  onDismiss: () -> Unit,
  onConfirm: (source: String, target: String, note: String) -> Unit,
) {
  var source by remember(initialSource) { mutableStateOf(initialSource) }
  var target by remember(initialTarget) { mutableStateOf(initialTarget) }
  var note by remember(initialNote) { mutableStateOf(initialNote) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, style = MaterialTheme.typography.titleLarge) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = source,
          onValueChange = { source = it },
          label = { Text("Istilah Sumber") },
          placeholder = { Text("Contoh: Nakama / 魔法 / السَّلَام") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("glossary_source_input"),
        )
        OutlinedTextField(
          value = target,
          onValueChange = { target = it },
          label = { Text("Terjemahan Wajib") },
          placeholder = { Text("Contoh: Rekan / Sihir") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("glossary_target_input"),
        )
        OutlinedTextField(
          value = note,
          onValueChange = { note = it },
          label = { Text("Catatan Konteks (opsional)") },
          placeholder = { Text("Misal: nama karakter / istilah fiqih") },
          maxLines = 2,
          modifier = Modifier.fillMaxWidth().testTag("glossary_note_input"),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = { onConfirm(source.trim(), target.trim(), note.trim()) },
        enabled = source.isNotBlank() && target.isNotBlank(),
        modifier = Modifier.testTag("glossary_save_button"),
      ) {
        Text(stringResource(R.string.action_save))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel))
      }
    },
  )
}
